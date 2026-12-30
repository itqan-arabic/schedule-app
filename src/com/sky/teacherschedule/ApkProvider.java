package com.sky.teacherschedule;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
/** يقدّم ملف APK المنزّل لمثبّت أندرويد */
public class ApkProvider extends ContentProvider {
    File file(Uri uri){
        String name=uri.getLastPathSegment();
        File f=new File(new File(getContext().getFilesDir(),"updates"),name);
        if(f.exists())return f;
        return new File(getContext().getCacheDir(),name);
    }
    public boolean onCreate(){return true;}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public String getType(Uri uri){return "application/vnd.android.package-archive";}
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){
        File f=file(u);
        MatrixCursor c=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(),f.length()});
        return c;
    }
    public Uri insert(Uri u,ContentValues v){return null;}
    public int delete(Uri u,String s,String[] a){return 0;}
    public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
}
