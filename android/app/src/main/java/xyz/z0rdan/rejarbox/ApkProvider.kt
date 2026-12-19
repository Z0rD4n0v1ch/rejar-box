package xyz.z0rdan.rejarbox

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

class ApkProvider:ContentProvider(){
    override fun onCreate()=true
    override fun getType(uri:Uri)="application/vnd.android.package-archive"
    private fun file(uri:Uri):File{
        require(uri.path=="/RejarBox.apk")
        return File(requireNotNull(context).cacheDir,"RejarBox.apk")
    }
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        require(mode=="r")
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,sort:String?):MatrixCursor{
        val f=file(uri)
        val cols=projection?:arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
        return MatrixCursor(cols).apply{addRow(cols.map{when(it){OpenableColumns.DISPLAY_NAME->f.name;OpenableColumns.SIZE->f.length();else->null}})}
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=null
    override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
    override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=0
}
