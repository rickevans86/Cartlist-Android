package com.cartlist.android;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Read-only provider; only the verified private-cache APK is shared with Android's installer. */
public final class UpdateFileProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File apk(Uri uri)throws FileNotFoundException{
        if(getContext()==null||!"content".equals(uri.getScheme())||!(getContext().getPackageName()+".updates").equals(uri.getAuthority())||!"/apk".equals(uri.getPath()))throw new FileNotFoundException("Unknown update file.");
        File f=new File(getContext().getCacheDir(),AppUpdater.APK_FILE);
        if(!f.isFile())throw new FileNotFoundException("Update file unavailable.");
        return f;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only.");
        return ParcelFileDescriptor.open(apk(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){try{apk(uri);return "application/vnd.android.package-archive";}catch(FileNotFoundException e){return null;}}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String sortOrder){
        File f;try{f=apk(uri);}catch(FileNotFoundException e){return null;}
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(cols,1);Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]="Cartlist-update.apk";else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();}
        c.addRow(row);return c;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("Read only");}
    @Override public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException("Read only");}
    @Override public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException("Read only");}
}
