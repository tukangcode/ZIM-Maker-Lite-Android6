// SPDX-License-Identifier: GPL-3.0-or-later
package id.zimkit.lite;

import java.io.*;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.net.URLEncoder;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Uncompressed ZIM 6.3. One input at a time, sequential output, no file-sized array. */
public final class Zim {
    public static final int BUFFER=32768, LIMIT=256;
    public interface Source { InputStream open() throws IOException; }
    public interface Progress { void update(long done, long total) throws IOException; }
    public static final class File {
        final String name, mime;
        final long size;
        final Source source;
        public File(String name, String mime, long size, Source source) {
            this.name=name; this.mime=mime; this.size=size; this.source=source;
        }
    }
    private static class Entry {
        byte[] key, title;
        String mime;
        Source source;
        long size, clusterPos, dirPos;
        int index, cluster, redirect=-1;
        boolean article;
        Entry(String key,String title,String mime,long size,Source source) {
            this.key=key.getBytes(UTF_8); this.title=title.getBytes(UTF_8);
            this.mime=mime; this.size=size; this.source=source;
        }
        Entry(String key,String mime,final byte[] data) {
            this(key,"",mime,data.length,()->new ByteArrayInputStream(data));
        }
    }
    private static int compare(byte[] a,byte[] b) {
        for(int i=0;i<Math.min(a.length,b.length);i++) {
            int d=(a[i]&255)-(b[i]&255);
            if(d!=0)return d;
        }
        return a.length-b.length;
    }
    private static String esc(String s) {
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");
    }
    private static void le(OutputStream o,long n,int width)throws IOException {
        for(int i=0;i<width;i++){o.write((int)(n&255)); n>>>=8;}
    }
    private static MessageDigest md5() {
        return new ZimChecksum();
        
    }
    private static void meta(List<Entry> rows,String key,String value){
        rows.add(new Entry("M"+key,key.equals("Counter")?"text/plain":"text/plain;charset=UTF-8",value.getBytes(UTF_8)));
    }
    public static void build(List<File> files,String title,String creator,String lang,byte[] icon,
                             OutputStream dest,Progress progress)throws IOException {
        title=title.trim(); creator=creator.trim();
        if(title.isEmpty()||title.length()>100||creator.length()>80||!lang.matches("[a-z]{3}"))
            throw new IOException("Check title, creator and language.");
        if(creator.isEmpty())creator="ZIM Maker Lite";
        if(files.isEmpty()||files.size()>LIMIT)throw new IOException("Choose 1 to 256 files.");
        List<Entry> rows=new ArrayList<>(), front=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        Map<String,Integer> types=new TreeMap<>();
        StringBuilder page=new StringBuilder("<!doctype html><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>")
            .append(esc(title)).append("</title><style>body{font:17px/1.6 sans-serif;max-width:42em;margin:auto;padding:1em;overflow-wrap:break-word}li{padding:.45em}a{color:#473585}</style><h1>")
            .append(esc(title)).append("</h1><p>").append(esc(creator)).append("</p><ol>");
        for(File f:files){
            String n=f.name;
            if(n.trim().isEmpty()||n.equals(".")||n.equals("..")||n.getBytes(UTF_8).length>255||
               n.matches("(?s).*[\\x00-\\x1f/\\\\].*")||!seen.add(n))throw new IOException("Duplicate or invalid filename: "+n);
            if(f.size<0||f.size>0xfffffff7L)throw new IOException("Unknown size or file too large: "+n);
            String m=f.mime;
            if(m==null||m.length()>80||!m.matches("[a-zA-Z0-9.+_-]+/[a-zA-Z0-9.+_-]+"))m="application/octet-stream";
            types.put(m,types.containsKey(m)?types.get(m)+1:1);
            Entry e=new Entry("Cfiles/"+n,n,m,f.size,f.source);
            e.article=m.equals("text/html")||m.equals("application/pdf")||m.equals("text/plain");
            rows.add(e);
            page.append("<li><a href=\"files/").append(URLEncoder.encode(n,"UTF-8").replace("+","%20")).append("\">").append(esc(n)).append("</a></li>");
        }
        Entry home=new Entry("Cindex.html","text/html",page.append("</ol>").toString().getBytes(UTF_8));
        home.title=title.getBytes(UTF_8); home.article=true; rows.add(home);
        types.put("text/html",types.containsKey("text/html")?types.get("text/html")+1:1);
        StringBuilder counter=new StringBuilder();
        for(String t:types.keySet()){if(counter.length()>0)counter.append(';');counter.append(t).append('=').append(types.get(t));}
        meta(rows,"Title",title);meta(rows,"Name","lite_"+Integer.toHexString(title.hashCode())+"_"+lang);
        meta(rows,"Creator",creator);meta(rows,"Publisher",creator);meta(rows,"Language",lang);
        meta(rows,"Date",new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date()));
        meta(rows,"Counter",counter.toString());meta(rows,"Description",title+" · "+files.size()+" files");
        meta(rows,"Tags","_ftindex:no");
        rows.add(new Entry("MIllustration_48x48@1","image/png",icon));
        Collections.sort(rows,(a,b)->compare(a.key,b.key));
        for(int i=0;i<rows.size();i++){Entry e=rows.get(i);e.index=i;if(e.article)front.add(e);}
        Collections.sort(front,(a,b)->compare(a.title,b.title));
        ByteArrayOutputStream listing=new ByteArrayOutputStream();
        for(Entry e:front)le(listing,e.index,4);
        int main=rows.size();
        Entry redirect=new Entry("WmainPage","",null,0,null);redirect.redirect=home.index;rows.add(redirect);
        rows.add(new Entry("Xlisting/titleOrdered/v1","application/octet-stream+zimlisting",listing.toByteArray()));
        List<String> mimes=new ArrayList<>();
        for(Entry e:rows)if(e.mime!=null&&!mimes.contains(e.mime))mimes.add(e.mime);
        Collections.sort(mimes);
        ByteArrayOutputStream table=new ByteArrayOutputStream();
        for(String m:mimes){table.write(m.getBytes(UTF_8));table.write(0);}
        table.write(0);
        long pos=80+table.size();
        int clusters=0;
        for(Entry e:rows)if(e.redirect<0){e.cluster=clusters++;e.clusterPos=pos;pos+=9+e.size;}
        for(Entry e:rows){
            e.dirPos=pos;
            pos+=(e.redirect<0?16:12)+(e.key.length-1)+1+e.title.length+1;
        }
        long dir=pos, clusterTable=dir+8L*rows.size(), end=clusterTable+8L*clusters;
        MessageDigest md=md5();
        BufferedOutputStream out=new BufferedOutputStream(new DigestOutputStream(dest,md),8192);
        le(out,0x044d495a,4);le(out,6,2);le(out,3,2);
        Random random=new Random(); UUID id=new UUID((random.nextLong() & ~0xf000L) | 0x4000L,(random.nextLong() & 0x3fffffffffffffffL) | Long.MIN_VALUE);
        le(out,Long.reverseBytes(id.getMostSignificantBits()),8);le(out,Long.reverseBytes(id.getLeastSignificantBits()),8);
        le(out,rows.size(),4);le(out,clusters,4);le(out,dir,8);le(out,-1,8);le(out,clusterTable,8);
        le(out,80,8);le(out,main,4);le(out,-1,4);le(out,end,8);
        table.writeTo(out);
        byte[] buffer=new byte[BUFFER];
        for(Entry e:rows)if(e.redirect<0){
            out.write(1);le(out,8,4);le(out,e.size+8,4);
            progress.update(e.clusterPos,end);
            try(InputStream in=e.source.open()){
                if(in==null)throw new IOException("Cannot open file");
                long copied=0;
                while(copied<e.size){
                    int count=in.read(buffer,0,(int)Math.min(buffer.length,e.size-copied));
                    if(count<=0)throw new EOFException("Input shorter than declared.");
                    out.write(buffer,0,count);copied+=count;
                    progress.update(e.clusterPos+9+copied,end);
                }
                if(in.read()!=-1)throw new IOException("Input size changed.");
            }
        }
        for(Entry e:rows){
            le(out,e.redirect<0?mimes.indexOf(e.mime):65535,2);
            out.write(0);out.write(e.key[0]);le(out,0,4);
            if(e.redirect<0){le(out,e.cluster,4);le(out,0,4);}else le(out,e.redirect,4);
            out.write(e.key,1,e.key.length-1);out.write(0);out.write(e.title);out.write(0);
        }
        for(Entry e:rows)le(out,e.dirPos,8);
        for(Entry e:rows)if(e.redirect<0)le(out,e.clusterPos,8);
        out.flush();dest.write(md.digest());dest.flush();progress.update(end,end);
    }
    public static boolean verify(InputStream src,Progress progress)throws IOException {
        DataInputStream in=new DataInputStream(src);
        byte[] buf=new byte[BUFFER];in.readFully(buf,0,80);
        if(buf[0]!=90||buf[1]!=73||buf[2]!=77||buf[3]!=4)throw new IOException("Not a ZIM file");
        long end=0;
        for(int i=79;i>=72;i--)end=(end<<8)|(buf[i]&255);
        if(end<80||end>Long.MAX_VALUE/101)throw new IOException("Invalid checksum position.");
        MessageDigest md=md5();md.update(buf,0,80);
        long pos=80;
        while(pos<end){
            int n=in.read(buf,0,(int)Math.min(end-pos,buf.length));
            if(n<=0)throw new EOFException("Incomplete file");
            md.update(buf,0,n);pos+=n;progress.update(pos,end);
        }
        byte[] expected=new byte[16];in.readFully(expected);
        return in.read()==-1&&MessageDigest.isEqual(expected,md.digest());
    }
}

