// SPDX-License-Identifier: GPL-3.0-or-later
package id.zimkit.lite;

import java.security.MessageDigest;

/** Incremental MD5 for the required ZIM corruption check only. Never for authentication. */
final class ZimChecksum extends MessageDigest {
    private static final int[] ROT={7,12,17,22,5,9,14,20,4,11,16,23,6,10,15,21};
    private static final int[] K=new int[64];
    static {for(int i=0;i<64;i++)K[i]=(int)(long)(Math.abs(Math.sin(i+1))*4294967296.0);}
    private final int[] m=new int[16], h=new int[4];
    private final byte[] block=new byte[64];
    private long length;
    ZimChecksum(){super("MD5");engineReset();}
    protected void engineReset(){
        h[0]=0x67452301;h[1]=0xefcdab89;h[2]=0x98badcfe;h[3]=0x10325476;length=0;
    }
    private void transform(byte[] bytes,int p){
        for(int j=0;j<16;j++,p+=4)
            m[j]=(bytes[p]&255)|((bytes[p+1]&255)<<8)|((bytes[p+2]&255)<<16)|(bytes[p+3]<<24);
        int a=h[0],b=h[1],c=h[2],d=h[3];
        for(int i=0;i<64;i++){
            int f,g;
            if(i<16){f=(b&c)|(~b&d);g=i;}
            else if(i<32){f=(d&b)|(~d&c);g=(5*i+1)&15;}
            else if(i<48){f=b^c^d;g=(3*i+5)&15;}
            else {f=c^(b|~d);g=(7*i)&15;}
            int t=b+Integer.rotateLeft(a+f+K[i]+m[g],ROT[(i/16)*4+(i&3)]);
            a=d;d=c;c=b;b=t;
        }
        h[0]+=a;h[1]+=b;h[2]+=c;h[3]+=d;
    }
    protected void engineUpdate(byte v){
        block[(int)(length++&63)]=v;
        if((length&63)==0)transform(block,0);
    }
    protected void engineUpdate(byte[] v,int off,int n){
        while(n>0&&(length&63)!=0){engineUpdate(v[off++]);n--;}
        while(n>=64){transform(v,off);off+=64;n-=64;length+=64;}
        if(n>0){System.arraycopy(v,off,block,0,n);length+=n;}
    }
    protected byte[] engineDigest(){
        long bits=length*8;
        engineUpdate((byte)128);
        while((length&63)!=56)engineUpdate((byte)0);
        for(int i=0;i<8;i++)engineUpdate((byte)(bits>>>(i*8)));
        byte[] out=new byte[16];
        for(int i=0;i<16;i++)out[i]=(byte)(h[i/4]>>>(8*(i&3)));
        engineReset();return out;
    }
}