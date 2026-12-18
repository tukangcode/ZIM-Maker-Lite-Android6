import id.zimkit.lite.Zim;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class EngineTest {
    static final Zim.Progress ignore=(a,b)->{};
    static void check(boolean b){if(!b)throw new AssertionError();}
    static Zim.File filler(String name,long n){
        return new Zim.File(name,"application/octet-stream",n,()->new InputStream(){
            long left=n;
            public int read(){return left-->0?42:-1;}
            public int read(byte[] buf,int start,int size){
                if(left==0)return -1;
                int len=(int)Math.min(left,size);
                Arrays.fill(buf,start,start+len,(byte)42); left-=len;return len;
            }
        });
    }
    public static void main(String[] args)throws Exception{
        byte[] icon=Files.readAllBytes(Paths.get("app/src/main/assets/icon.png"));
        List<Zim.File> files=new ArrayList<>();
        files.add(new Zim.File("Luna & 海.txt","text/plain",5,()->new ByteArrayInputStream("hello".getBytes("UTF-8"))));
        files.add(filler("big.bin",128L*1024*1024));
        for(int i=2;i<256;i++)files.add(filler("data"+i+".bin",i));
        File dest=new File(args[0]);
        try(OutputStream out=new FileOutputStream(dest)){
            Zim.build(files,"Lite Test","Lilith","ind",icon,out,ignore);
        }
        try(InputStream in=new FileInputStream(dest)){check(Zim.verify(in,ignore));}
        try(RandomAccessFile rw=new RandomAccessFile(dest,"rw")){
            rw.seek(90000);int c=rw.read();rw.seek(90000);rw.write(c^1);
            try(InputStream in=new FileInputStream(dest)){check(!Zim.verify(in,ignore));}
            rw.seek(90000);rw.write(c);
        }
        for(List<Zim.File> invalid:Arrays.asList(Arrays.asList(filler("x",3),filler("x",9)),
                Arrays.asList(filler("../y",32)),Arrays.asList(new Zim.File("short","text/plain",8,()->new ByteArrayInputStream(new byte[3]))))){
            try{Zim.build(invalid,"X","","eng",icon,new ByteArrayOutputStream(),ignore);throw new AssertionError();}
            catch(IOException expected){}
        }
        System.out.println("PASS. 256 files. Archive "+dest.length()+" bytes. JVM heap limit "+Runtime.getRuntime().maxMemory()+" bytes.");
    }
}
