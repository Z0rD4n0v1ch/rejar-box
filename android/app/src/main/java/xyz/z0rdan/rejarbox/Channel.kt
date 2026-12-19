package xyz.z0rdan.rejarbox

import org.json.JSONObject
import java.io.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal const val FEED = "https://raw.githubusercontent.com/Z0rD4n0v1ch/rejar-box/main/updates/"
internal const val MAX_INDEX = 2*1024*1024
internal data class Entry(val hash:String,val size:Long)
internal data class Edition(val id:Long,val files:Map<String,Entry>,val notes:String,val min:Int,
                            val apkCode:Int,val apk:Entry?)
private val hashPattern=Regex("[0-9a-f]{64}")
private fun entry(j:JSONObject,limit:Long):Entry {
    val h=j.getString("sha256")
    val n=j.getLong("size")
    require(hashPattern.matches(h)&&n in 0..limit)
    return Entry(h,n)
}
private fun hex(bytes:ByteArray)=bytes.joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
private fun digest(input:InputStream,out:OutputStream?,limit:Long):Entry {
    val md=MessageDigest.getInstance("SHA-256")
    val b=ByteArray(32768)
    var total=0L
    while(true){
        val n=input.read(b)
        if(n<0)break
        total+=n
        require(total<=limit)
        md.update(b,0,n);out?.write(b,0,n)
    }
    return Entry(hex(md.digest()),total)
}
private fun File.atomic(bytes:ByteArray){
    val tmp=File(parentFile,"$name.tmp")
    tmp.outputStream().use{it.write(bytes);it.fd.sync()}
    check(tmp.renameTo(this))
}

// Only an authenticated manifest can map a URL to a content hash.
internal class Channel(val root:File,key:ByteArray,base:String,val appCode:Int) {
    private val verifier=KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(key))
    private val builtIn=decode(JSONObject(base))
    private val live=File(root,"live")
    private val previous=File(root,"previous")
    private val trial=File(root,"trial")
    private val blocked=File(root,"blocked")
    private val pending=File(root,"pending")
    @Volatile var current=builtIn
        private set
    init {root.mkdirs()}
    private fun decode(j:JSONObject):Edition {
        require(j.getInt("format")==1 && j.getString("package")=="xyz.z0rdan.rejarbox")
        val f=j.getJSONObject("files")
        require(f.length() in 1..6000)
        val files=mutableMapOf<String,Entry>()
        var total=0L
        for(path in f.keys()){
            require(path.length<=220 && !path.startsWith('/') && !path.contains("..") && !path.contains('\\'))
            val item=entry(f.getJSONObject(path),64L*1024*1024)
            total+=item.size
            require(total<=512L*1024*1024)
            files[path]=item
        }
        require(listOf("index.html","games/list.js","transfer.html","hub/device.js").all{it in files})
        val a=j.optJSONObject("apk")
        return Edition(j.getLong("revision"),files,j.optString("notes","").take(600),j.getInt("minCode"),
            a?.getInt("code")?:0,a?.let{entry(it,96L*1024*1024)})
    }
    fun verify(raw:ByteArray):Edition{
        require(raw.size<=MAX_INDEX)
        val envelope=JSONObject(String(raw,Charsets.UTF_8))
        val data=Base64.getDecoder().decode(envelope.getString("payload"))
        val sig=Signature.getInstance("SHA256withRSA")
        sig.initVerify(verifier);sig.update(data)
        require(sig.verify(Base64.getDecoder().decode(envelope.getString("signature"))))
        return decode(JSONObject(String(data,Charsets.UTF_8)))
    }
    private fun File.edition()=runCatching{verify(readBytes())}.getOrNull()
    private fun stored(e:Entry)=File(root,e.hash)
    private fun valid(file:File,e:Entry)=file.isFile && file.length()==e.size &&
        file.inputStream().use{digest(it,null,e.size)}==e
    private fun usable(v:Edition)=v.id>=builtIn.id && v.min<=appCode &&
        v.files.all{(path,item)->builtIn.files[path]==item||valid(stored(item),item)}
    fun open(path:String,bundled:(String)->InputStream):InputStream{
        val item=current.files[path]?:throw FileNotFoundException()
        return if(builtIn.files[path]==item)bundled(path) else stored(item).inputStream()
    }
    fun ready()=pending.edition()
    fun canRollback()=live.isFile
    private fun block(id:Long){
        val prior=if(blocked.isFile)blocked.readText().toLongOrNull()?:0 else 0
        blocked.atomic(maxOf(id,prior).toString().toByteArray())
    }
    @Synchronized fun rollback(){
        if(live.exists()){
            block(live.edition()?.id?:0)
            if(previous.isFile)live.atomic(previous.readBytes()) else check(live.delete())
            previous.delete()
        }
        trial.delete();pending.delete()
        current=live.edition()?.takeIf{usable(it)}?:builtIn
        if(current===builtIn)live.delete()
    }
    @Synchronized fun activate(){
        if(trial.exists())rollback()
        if(live.exists()){
            val v=live.edition()
            if(v==null||!usable(v))rollback() else current=v
        }
        val next=ready()
        if(next!=null && next.id>current.id && usable(next)){
            if(live.exists())previous.atomic(live.readBytes()) else previous.delete()
            trial.atomic(next.id.toString().toByteArray())
            live.atomic(pending.readBytes())
            current=next
        }
        pending.delete()
        clean()
    }
    private fun clean(){
        val keep=(current.files.values+(previous.edition()?.files?.values?:emptyList())).map{it.hash}.toSet()
        root.listFiles()?.filter{hashPattern.matches(it.name)&&it.name !in keep}?.forEach{it.delete()}
    }
    fun testing()=trial.exists()
    @Synchronized fun confirm(){trial.delete()}
    fun download(dest:File,e:Entry,read:(String)->InputStream,suffix:String=""){
        val partial=File(dest.parentFile,dest.name+".partial")
        try{
            val actual=read("files/"+e.hash+suffix).use{input->
                partial.outputStream().use{out->digest(input,out,e.size).also{out.fd.sync()}}
            }
            require(actual==e)
            check(partial.renameTo(dest))
        }finally{partial.delete()}
    }
    @Synchronized fun stage(raw:ByteArray,read:(String)->InputStream):Int{
        val next=verify(raw)
        if(next.min>appCode||next.id<=current.id||next.id<=(ready()?.id?:0L))return 0
        if(blocked.exists()&&next.id<=blocked.readText().toLong())return 0
        var count=0
        for((path,e) in next.files){
            if(builtIn.files[path]==e||valid(stored(e),e))continue
            download(stored(e),e,read);count++
        }
        pending.atomic(raw)
        return count
    }
}
