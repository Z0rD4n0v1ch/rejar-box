package xyz.z0rdan.rejarbox

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.Executors

// Document access is limited to one user-picked file. No storage or internet permission.
@Suppress("DEPRECATION")
class CloudFile(private val activity: Activity, private val web: WebView) {
    private val prefs = activity.getSharedPreferences("cloud55", Activity.MODE_PRIVATE)
    private val resolver = activity.contentResolver
    private val grant = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private val maxBytes = 2 * 1024 * 1024
    private val worker = Executors.newSingleThreadExecutor()

    fun choose(create: Boolean) {
        val intent = Intent(if (create) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .addFlags(grant or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            .setType(if (create) "application/json" else "*/*")
        if (create) intent.putExtra(Intent.EXTRA_TITLE, "RejarBox-Cloud.json")
        runCatching { activity.startActivityForResult(intent, if (create) 55 else 56) }
            .onFailure { reply("pick", JSONObject().put("error","picker")) }
    }
    private fun release(uri: Uri) {
        runCatching { resolver.releasePersistableUriPermission(uri, grant) }
    }
    private fun read(uri: Uri): ByteArray {
        val buf = ByteArray(maxBytes+1)
        var used=0
        requireNotNull(resolver.openInputStream(uri)).use { input ->
            while (used < buf.size) {
                val n=input.read(buf,used,buf.size-used)
                if (n<0) break
                require(n>0)
                used+=n
            }
        }
        require(used<=maxBytes)
        return buf.copyOf(used)
    }
    private fun hash(bytes:ByteArray) = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes),Base64.NO_WRAP)
    private fun uri()=prefs.getString("uri",null)?.let { Uri.parse(it) }
    private fun reply(id:String,value:JSONObject) {
        val b64=Base64.encodeToString(value.toString().toByteArray(),Base64.NO_WRAP)
        activity.runOnUiThread {
            if (!activity.isDestroyed && !activity.isFinishing)
                web.evaluateJavascript("window.rbCloudReply && window.rbCloudReply('$id','$b64')",null)
        }
    }
    fun result(request:Int,result:Int,data:Intent?):Boolean {
        if(request!=55 && request!=56)return false
        val target=data?.data
        if(result!=Activity.RESULT_OK || target==null || target.scheme!="content"){
            reply("pick",JSONObject().put("error","cancel"))
            return true
        }
        worker.execute {
            val old=uri()
            try {
                resolver.takePersistableUriPermission(target,grant)
                val bytes=read(target)
                if(request==55)require(bytes.isEmpty())
                else {
                    val obj=JSONObject(String(bytes,Charsets.UTF_8))
                    require(obj.getString("format")=="RejarBox" && obj.getInt("version")==1 && obj.getJSONObject("data").length()>0)
                }
                check(prefs.edit().putString("uri",target.toString()).putBoolean("fresh",request==55).commit())
                if(old!=null && old!=target)release(old)
                reply("pick",JSONObject())
            } catch(_:Exception) {
                if(target!=old)release(target)
                reply("pick",JSONObject().put("error","permission"))
            }
        }
        return true
    }
    @JavascriptInterface fun linked():Boolean = uri()!=null
    @JavascriptInterface fun request(id:String,action:String,expected:String,text:String) {
        if(!id.matches(Regex("[a-z0-9]{1,48}")) || text.length>maxBytes)return
        worker.execute {
            val response=try {
                val target=requireNotNull(uri())
                if(action=="disconnect"){
                    check(prefs.edit().clear().commit())
                    release(target)
                    JSONObject()
                }else{
                    val before=read(target)
                    val token=hash(before)
                    if(action=="read"){
                        JSONObject().put("token",token).put("text",String(before,Charsets.UTF_8))
                            .put("fresh",prefs.getBoolean("fresh",false))
                    }else if(token!=expected){
                        JSONObject().put("error","changed")
                    }else{
                        require(action=="write" && (before.isNotEmpty() || prefs.getBoolean("fresh",false)))
                        val bytes=text.toByteArray()
                        require(bytes.size<=maxBytes)
                        val doc=JSONObject(text)
                        require(doc.getString("format")=="RejarBox" && doc.getInt("version")==1 && doc.getJSONObject("data").length()>0)
                        if(before.isNotEmpty()){
                            val old=JSONObject(String(before,Charsets.UTF_8))
                            require(old.getString("format")=="RejarBox" && old.getInt("version")==1)
                        }
                        // Retain the previous bytes locally before a provider truncates its file.
                        if(before.isNotEmpty())activity.openFileOutput("cloud-before.json",Activity.MODE_PRIVATE).use { it.write(before) }
                        requireNotNull(resolver.openOutputStream(target,"wt")).use { it.write(bytes) }
                        check(read(target).contentEquals(bytes))
                        prefs.edit().putBoolean("fresh",false).apply()
                        JSONObject().put("token",hash(bytes))
                    }
                }
            }catch(_:Exception){JSONObject().put("error","io")}
            reply(id,response)
        }
    }
    fun close(){worker.shutdown()}
}
