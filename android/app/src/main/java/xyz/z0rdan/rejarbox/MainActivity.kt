@file:Suppress("DEPRECATION")
package xyz.z0rdan.rejarbox

import android.app.Activity
import android.content.pm.ActivityInfo
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.view.*
import android.webkit.*
import android.widget.*
import org.json.JSONTokener
import java.io.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

private const val HOST = "appassets.androidplatform.net"
private const val HOME = "https://$HOST/"
private const val IMPORT = 10
private const val EXPORT = 11
private const val LIMIT = 2 * 1024 * 1024

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var cloud: CloudFile
    private var pendingExport: String? = null
    private var checked=false
    private var axes = emptySet<String>()
    private val held = mutableSetOf<String>()
    private lateinit var channel:Channel
    private val prefs by lazy { getSharedPreferences("updates",MODE_PRIVATE) }
    private val busy=java.util.concurrent.atomic.AtomicBoolean()
    private var status="Проверка при запуске"
    private var offer:Edition?=null
    private var label:TextView?=null
    private var sheet:AlertDialog?=null
    private fun allowed():Boolean{
        val cm=getSystemService(ConnectivityManager::class.java)?:return false
        val caps=cm.getNetworkCapabilities(cm.activeNetwork)?:return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
          (!prefs.getBoolean("wifi",true)||caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
    }
    private fun fetch(path:String):InputStream{
        check(allowed())
        val con=URL(FEED+path).openConnection() as HttpsURLConnection
        con.instanceFollowRedirects=false;con.connectTimeout=8500;con.readTimeout=16000
        con.useCaches=false
        try{
            if(con.responseCode!=200)throw IOException("HTTP "+con.responseCode)
            return object:FilterInputStream(con.inputStream){
                override fun read(b:ByteArray,off:Int,len:Int):Int{
                    check(allowed());return super.read(b,off,len)
                }
                override fun close(){try{super.close()}finally{con.disconnect()}}
            }
        }catch(e:Exception){con.disconnect();throw e}
    }
    private fun report(msg:String){
        status=msg
        label?.text="Rejar Box 1.2.3 · Каталог "+channel.current.id+"\n"+msg
    }
    private fun checkUpdates(manual:Boolean){
        if(!manual&&!prefs.getBoolean("auto",true)){report("Автопроверка выключена");return}
        if(!allowed()){report(if(prefs.getBoolean("wifi",true))"Ожидание Wi-Fi" else "Нет подключения");return}
        if(!busy.compareAndSet(false,true))return
        report("Проверяем обновления…")
        Thread{
            var edition:Edition?=null
            val result=try{
                val raw=fetch("channel.json").use{input->
                    val bytes=ByteArrayOutputStream()
                    val buffer=ByteArray(8192)
                    while(true){
                        val n=input.read(buffer);if(n<0)break
                        require(bytes.size()+n<=MAX_INDEX)
                        bytes.write(buffer,0,n)
                    }
                    bytes.toByteArray()
                }
                val next=channel.verify(raw)
                edition=next
                val count=channel.stage(raw,::fetch)
                when{
                    next.min>channel.appCode->"Для нового каталога требуется обновление APK"
                    channel.ready()!=null->"Каталог готов. Загружено файлов: $count"
                    next.id>channel.current.id->"Эта версия ранее отменена"
                    else->"Обновлений каталога нет"
                }
            }catch(e:Exception){
                when{
                    e.message=="HTTP 404"->"Канал обновлений пока не опубликован"
                    e is IOException || e is IllegalStateException->"Загрузка прервана. Текущая версия сохранена"
                    else->"Обновление не прошло проверку"
                }
            }
            runOnUiThread{
                busy.set(false)
                if(!isDestroyed&&!isFinishing){
                    val candidate=edition?.takeIf{it.apkCode>channel.appCode}
                    offer=candidate
                    report(result)
                    if(sheet?.isShowing==true)updates()
                    else if(manual||channel.ready()!=null||candidate!=null)toast(result+if(candidate!=null)" · Доступен новый APK" else "")
                }
            }
        }.start()
    }
    private fun updates(){
        sheet?.dismiss()
        val pane=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(40,18,40,26)}
        label=TextView(this).also{pane.addView(it)}
        report(status)
        fun option(key:String,title:String){
            pane.addView(CheckBox(this).apply{
                text=title;isChecked=prefs.getBoolean(key,true)
                setOnCheckedChangeListener{_,on->prefs.edit().putBoolean(key,on).apply()}
            })
        }
        fun action(title:String,fn:()->Unit){
            pane.addView(Button(this).apply{text=title;isAllCaps=false;setOnClickListener{fn()}})
        }
        option("auto","Проверять при запуске")
        option("wifi","Загружать только по Wi-Fi")
        if(!busy.get()){
            action("Проверить сейчас"){checkUpdates(true)}
            val ready=channel.ready()
            if(ready!=null){
                pane.addView(TextView(this).apply{text=ready.notes})
                action("Применить каталог "+ready.id){switchEdition(false)}
            }
            offer?.let{version->
                action("Загрузить APK · сборка "+version.apkCode){install(version)}
            }
            if(channel.canRollback())action("Откатить каталог"){switchEdition(true)}
        }
        sheet=AlertDialog.Builder(this).setTitle("Обновления").setView(ScrollView(this).apply{addView(pane)})
            .setNegativeButton("Позже",null).show()
    }
    private fun switchEdition(rollback:Boolean){
        if(!busy.compareAndSet(false,true))return
        sheet?.dismiss()
        Thread{
            val ok=runCatching{if(rollback)channel.rollback() else channel.activate()}.isSuccess
            runOnUiThread{
                busy.set(false)
                if(!isDestroyed){
                    if(!ok)toast("Не удалось переключить каталог")
                    report("Активный каталог: "+channel.current.id)
                    web.loadUrl(HOME)
                }
            }
        }.start()
    }
    private fun install(version:Edition){
        val entry=version.apk?:return
        if(!allowed()){report("Проверьте сеть и режим Wi-Fi");return}
        if(!packageManager.canRequestPackageInstalls()){
            runCatching{startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:$packageName")))}
            toast("После разрешения повторите загрузку APK")
            return
        }
        if(!busy.compareAndSet(false,true))return
        report("Скачиваем и проверяем APK…")
        Thread{
            val result=runCatching{
                val file=File(cacheDir,"RejarBox.apk")
                channel.download(file,entry,::fetch,".apk")
                val flags=android.content.pm.PackageManager.GET_SIGNATURES
                val candidate=requireNotNull(packageManager.getPackageArchiveInfo(file.absolutePath,flags))
                val own=packageManager.getPackageInfo(packageName,flags)
                require(candidate.packageName==packageName && candidate.versionCode==version.apkCode &&
                    candidate.versionCode>own.versionCode && !own.signatures.isNullOrEmpty() &&
                    own.signatures.contentEquals(candidate.signatures))
            }
            runOnUiThread{
                busy.set(false)
                if(!isDestroyed){
                    if(result.isFailure)report("Не удалось загрузить или проверить APK")
                    else{
                        report("APK проверен")
                        val uri=Uri.parse("content://$packageName.updates/RejarBox.apk")
                        runCatching{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{toast("Установщик недоступен")}
                    }
                }
            }
        }.start()
    }
    private fun health(){
        if(!channel.testing())return
        web.evaluateJavascript("!!(document.querySelector('#playBtn') && document.querySelector('.cart') && window.rejarPad)"){ok->
            if(ok=="true"){channel.confirm();if(!checked){checked=true;checkUpdates(false)}}
            else{toast("Ошибка запуска. Возвращаем прежний каталог");switchEdition(true)}
        }
    }
    private val buttons = mapOf(
        KeyEvent.KEYCODE_DPAD_LEFT to "ArrowLeft", KeyEvent.KEYCODE_DPAD_RIGHT to "ArrowRight",
        KeyEvent.KEYCODE_DPAD_UP to "ArrowUp", KeyEvent.KEYCODE_DPAD_DOWN to "ArrowDown",
        KeyEvent.KEYCODE_BUTTON_A to "Space", KeyEvent.KEYCODE_BUTTON_B to "KeyK",
        KeyEvent.KEYCODE_BUTTON_X to "KeyJ", KeyEvent.KEYCODE_BUTTON_Y to "KeyL",
        KeyEvent.KEYCODE_BUTTON_L1 to "KeyI", KeyEvent.KEYCODE_BUTTON_R1 to "KeyQ",
        KeyEvent.KEYCODE_BUTTON_START to "Escape", KeyEvent.KEYCODE_BUTTON_SELECT to "Back"
    )
    private fun local(uri: Uri) = uri.scheme=="https" && uri.authority==HOST
    private fun response(uri: Uri): WebResourceResponse {
        fun missing()=WebResourceResponse("text/plain","utf-8",404,"Not Found",emptyMap(),ByteArrayInputStream(byteArrayOf()))
        if(!local(uri)) return missing()
        var path=(uri.path ?: "/").removePrefix("/")
        if(path.isEmpty() || path.endsWith('/')) path+="index.html"
        if(path.contains("..") || path.startsWith('/') || path.contains('\\')) return missing()
        val mime=when(path.substringAfterLast('.')){
            "html" -> "text/html"
            "css" -> "text/css"
            "js" -> "application/javascript"
            "woff2" -> "font/woff2"
            "webmanifest","json" -> "application/json"
            "png" -> "image/png"
            "jpg" -> "image/jpeg"
            "mp3" -> "audio/mpeg"
            else -> "application/octet-stream"
        }
        return try {
            WebResourceResponse(mime,if(mime.startsWith("text/")||mime.contains("javascript")) "UTF-8" else null,
                200,"OK",mapOf("Cache-Control" to "no-store","Content-Security-Policy" to
                "default-src 'self' data: blob:; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; frame-src 'none'; object-src 'none'; base-uri 'none'"),channel.open(path){assets.open("www/$it")})
        } catch (_:Exception){ missing() }
    }
    private fun immersive(){
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus) immersive()
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        immersive()
        val root=FrameLayout(this)
        web=WebView(this)
        web.setBackgroundColor(Color.rgb(16,17,22))
        root.addView(web,FrameLayout.LayoutParams(-1,-1))
        val splash=TextView(this).apply{
            setBackgroundColor(Color.rgb(16,17,22));setTextColor(Color.rgb(192,250,85))
            text="REJAR BOX";textSize=32f;letterSpacing=.10f;gravity=Gravity.CENTER
        }
        root.addView(splash,FrameLayout.LayoutParams(-1,-1))
        setContentView(root)
        root.setOnApplyWindowInsetsListener { _, ins ->
            if(Build.VERSION.SDK_INT>=28) {
                val cut=ins.displayCutout
                root.setPadding(cut?.safeInsetLeft?:0,cut?.safeInsetTop?:0,cut?.safeInsetRight?:0,cut?.safeInsetBottom?:0)
            }
            ins
        }
        with(web.settings){
            javaScriptEnabled=true;domStorageEnabled=true
            allowFileAccess=false;allowContentAccess=false;blockNetworkLoads=true
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture=false
            setSupportZoom(false)
        }
        web.addJavascriptInterface(object {
            @JavascriptInterface fun pulse(ms:Int){
                if(ms in 1..120) (getSystemService(VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(ms.toLong(),VibrationEffect.DEFAULT_AMPLITUDE))
            }
        },"RejarHaptic")
        cloud=CloudFile(this,web)
        web.addJavascriptInterface(cloud,"RBCloud")
        web.webChromeClient=WebChromeClient()
        web.webViewClient=object:WebViewClient(){
            override fun onPageStarted(view:WebView,url:String,favicon:android.graphics.Bitmap?){
                super.onPageStarted(view,url,favicon)
                val page=Uri.parse(url)
                val game=local(page) && page.path?.startsWith("/games/")==true
                val mode=if(game) ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                         else ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                if(requestedOrientation!=mode) requestedOrientation=mode
            }
            override fun shouldInterceptRequest(view:WebView,req:WebResourceRequest)=response(req.url)
            override fun shouldOverrideUrlLoading(view:WebView,req:WebResourceRequest):Boolean{
                val u=req.url
                if(!local(u)){
                    if(req.isForMainFrame && req.hasGesture() && u.scheme=="https" && u.host=="github.com")
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW,u)) }
                    return true
                }
                if(u.path=="/updates"){
                    if(req.isForMainFrame)updates()
                    return true
                }
                if(u.path=="/cloud-new" || u.path=="/cloud-open"){
                    if(req.isForMainFrame && req.hasGesture() && view.url==HOME+"transfer.html")cloud.choose(u.path=="/cloud-new")
                    return true
                }
                if(u.path=="/export" || u.path=="/import"){
                    if(req.isForMainFrame && view.url==HOME+"transfer.html") choose(u.path=="/export")
                    return true
                }
                return false
            }
            override fun onPageFinished(view:WebView,url:String){
                if(splash.parent!=null) splash.animate().alpha(0f).setDuration(220).withEndAction{root.removeView(splash)}.start()
                axes=emptySet();held.clear()
                if(url==HOME||url==HOME+"index.html"){
                    if(channel.testing())health()
                    else if(!checked){checked=true;checkUpdates(false)}
                }
            }
        }
        channel=Channel(File(filesDir,"catalog"),assets.open("channel.der").use{it.readBytes()},
            assets.open("base.json").bufferedReader().use{it.readText()},packageManager.getPackageInfo(packageName,0).versionCode)
        Thread{
            runCatching{channel.activate()}
            runOnUiThread{if(!isDestroyed)web.loadUrl(HOME)}
        }.start()
    }
    private fun js(code:String){ web.evaluateJavascript(code,null) }
    private fun toast(msg:String)=Toast.makeText(this,msg,Toast.LENGTH_LONG).show()
    private fun choose(export:Boolean){
        fun picker(){
            val i=Intent(if(export) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(if(export)"application/json" else "*/*")
            if(export)i.putExtra(Intent.EXTRA_TITLE,"RejarBox.json")
            runCatching { startActivityForResult(i,if(export)EXPORT else IMPORT) }.onFailure { toast("Нет приложения для выбора файла") }
        }
        if(!export) picker() else web.evaluateJavascript("window.backupText()"){ result ->
            pendingExport=runCatching { JSONTokener(result).nextValue() as String }.getOrNull()
            if(pendingExport==null)toast("Нет сохранений для экспорта") else picker()
        }
    }
    override fun onActivityResult(request:Int,result:Int,data:Intent?){
        super.onActivityResult(request,result,data)
        if(cloud.result(request,result,data))return
        if(result!=RESULT_OK)return
        val uri=data?.data?:return
        if(uri.scheme!="content")return
        val payload=pendingExport
        pendingExport=null
        Thread {
            try{
                if(request==EXPORT){
                    val bytes=requireNotNull(payload).toByteArray()
                    require(bytes.size<=LIMIT)
                    requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
                    runOnUiThread { toast("Сохранения экспортированы") }
                }else if(request==IMPORT){
                    val buf=ByteArray(LIMIT+1)
                    var n=0
                    requireNotNull(contentResolver.openInputStream(uri)).use { stream ->
                        while(n<=LIMIT){val r=stream.read(buf,n,buf.size-n);if(r<=0)break;n+=r}
                    }
                    require(n in 1..LIMIT)
                    val b64=android.util.Base64.encodeToString(buf,0,n,android.util.Base64.NO_WRAP)
                    runOnUiThread {
                        if(web.url==HOME+"transfer.html") js("window.previewFile('$b64')")
                        else toast("Откройте перенос сохранений повторно")
                    }
                }
            }catch(_:Exception){runOnUiThread { toast("Не удалось обработать файл. Проверьте доступ и размер до 2 МБ.") }}
        }.start()
    }
    override fun onBackPressed(){
        web.evaluateJavascript("window.rejarBack && window.rejarBack()"){ action ->
            when(action){
                "\"handled\""->Unit
                "\"home\""->web.loadUrl(HOME)
                "\"game\""->AlertDialog.Builder(this).setTitle("Вернуться в библиотеку?")
                    .setMessage("Незавершённая миссия может начаться заново.")
                    .setNegativeButton("Остаться",null).setPositiveButton("Выйти"){_,_->web.loadUrl(HOME)}.show()
                else->finish()
            }
        }
    }
    private fun pad(code:String,down:Boolean){
        if(code=="Back"){if(down)onBackPressed();return}
        if(if(down)held.add(code) else held.remove(code)) js("window.rejarPad && window.rejarPad('$code',$down)")
    }
    override fun dispatchKeyEvent(e:KeyEvent):Boolean{
        val code=buttons[e.keyCode]
        if(code!=null && (e.isFromSource(InputDevice.SOURCE_GAMEPAD)||e.isFromSource(InputDevice.SOURCE_JOYSTICK)||e.isFromSource(InputDevice.SOURCE_DPAD))){
            if(e.repeatCount==0)pad(code,e.action==KeyEvent.ACTION_DOWN)
            return true
        }
        return super.dispatchKeyEvent(e)
    }
    override fun dispatchGenericMotionEvent(e:MotionEvent):Boolean{
        if(!e.isFromSource(InputDevice.SOURCE_JOYSTICK))return super.dispatchGenericMotionEvent(e)
        val x=e.getAxisValue(MotionEvent.AXIS_X)+e.getAxisValue(MotionEvent.AXIS_HAT_X)
        val y=e.getAxisValue(MotionEvent.AXIS_Y)+e.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val now=mutableSetOf<String>()
        if(x<-.5f)now.add("ArrowLeft") else if(x>.5f)now.add("ArrowRight")
        if(y<-.5f)now.add("ArrowUp") else if(y>.5f)now.add("ArrowDown")
        (axes-now).forEach{pad(it,false)};(now-axes).forEach{pad(it,true)};axes=now
        return true
    }
    override fun onPause(){
        held.toList().forEach{pad(it,false)};axes=emptySet()
        js("window.rejarPause && window.rejarPause()")
        web.onPause();web.pauseTimers();super.onPause()
    }
    override fun onResume(){super.onResume();web.resumeTimers();web.onResume();immersive()}
    override fun onDestroy(){cloud.close();web.stopLoading();(web.parent as? ViewGroup)?.removeView(web);web.destroy();super.onDestroy()}
}
