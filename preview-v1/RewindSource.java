package net.streamnova.tv;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.*;
import java.io.File;
import java.io.IOException;

/** The HLS loader can consume a recorded segment while its single upstream download is in flight. */
final class RewindSource extends BaseDataSource {
    private final DataSource files;
    private final LiveBuffer buffer;
    private LiveBuffer.Cursor cursor;
    private Uri uri;
    private long remaining;
    RewindSource(DataSource files,LiveBuffer buffer){super(false);this.files=files;this.buffer=buffer;}
    @Override public long open(DataSpec spec)throws IOException{
        Uri target=spec.uri;
        File file="file".equals(target.getScheme())&&target.getPath()!=null?new File(target.getPath()):null;
        if(file==null||!buffer.owns(file))return files.open(spec);
        transferInitializing(spec);
        cursor=buffer.cursor(file,spec.position);
        remaining=spec.length;uri=target;transferStarted(spec);
        return remaining;
    }
    @Override public int read(byte[] data,int off,int length)throws IOException{
        if(cursor==null)return files.read(data,off,length);
        if(length==0)return 0;
        if(remaining==0)return C.RESULT_END_OF_INPUT;
        int n=cursor.read(data,off,remaining==C.LENGTH_UNSET?length:(int)Math.min(length,remaining));
        if(n>0){if(remaining!=C.LENGTH_UNSET)remaining-=n;bytesTransferred(n);}
        return n;
    }
    @Override public Uri getUri(){return uri==null?files.getUri():uri;}
    @Override public void close()throws IOException{
        if(cursor==null){files.close();return;}
        try{cursor.close();}finally{cursor=null;uri=null;transferEnded();}
    }
}
