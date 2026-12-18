// SPDX-License-Identifier: GPL-3.0-or-later
package id.zimkit.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int PICK=1, SAVE=2, VERIFY=3;
    private final ArrayList<Uri> inputs=new ArrayList<>();
    private final ArrayList<View> controls=new ArrayList<>();
    private LinearLayout panel;
    private EditText title,author;
    private Spinner language;
    private Button save, cancel;
    private TextView summary,status;
    private ProgressBar bar;
    private volatile boolean cancelled;
    private boolean busy;
    private int lastPercent;

    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private <T extends View> T add(T v){
        panel.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    private TextView text(String s,int sp){
        TextView v=add(new TextView(this));v.setText(s);v.setTextSize(sp);
        v.setTextColor(0xff30284b);v.setPadding(0,dp(8),0,dp(6));return v;
    }
    private Button button(String s,View.OnClickListener fn){
        Button b=add(new Button(this));b.setAllCaps(false);b.setText(s);b.setOnClickListener(fn);controls.add(b);return b;
    }
    private EditText edit(String hint,int max){
        EditText v=add(new EditText(this));v.setSingleLine();v.setHint(hint);
        v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});controls.add(v);return v;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView root=new ScrollView(this);root.setBackgroundColor(0xfffaf8f5);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(14),dp(20),dp(26));root.addView(panel);setContentView(root);
        text("LUNA  /  LILITH     •     OFFLINE",12).setTypeface(Typeface.DEFAULT_BOLD);
        text("ZIM Maker Lite",32).setTypeface(Typeface.SERIF);
        text("Pack local files into a Kiwix archive. Up to 256 files, one at a time.",15);
        title=edit("Collection title",100);author=edit("Creator (optional)",80);
        language=add(new Spinner(this));controls.add(language);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
            new String[]{"Bahasa Indonesia","English","Multilingual"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        language.setAdapter(adapter);language.setMinimumHeight(dp(48));
        button("+  Add local files",v->choose(PICK));
        summary=text("",14);
        button("Clear selection",v->{inputs.clear();refresh();});
        save=button("Build & save ZIM",v->{
            if(title.getText().toString().trim().isEmpty()){title.setError("Enter a title");return;}
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            String name=title.getText().toString().trim().replaceAll("[^a-zA-Z0-9_-]+","_");
            i.putExtra(Intent.EXTRA_TITLE,name+".zim");
            launch(i,SAVE);
        });
        save.setBackgroundColor(0xff51418e);save.setTextColor(Color.WHITE);
        button("Verify a ZIM",v->choose(VERIFY));
        bar=add(new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal));
        status=text("Use trusted local files. Keep this screen open during a build.",14);
        cancel=button("Cancel operation",v->{cancelled=true;status.setText("Stopping…");});
        controls.remove(cancel);button("About me",v->about());
        if(state!=null){
            ArrayList<Uri> saved=state.getParcelableArrayList("files");if(saved!=null)inputs.addAll(saved);
            title.setText(state.getString("title",""));author.setText(state.getString("author",""));
            language.setSelection(state.getInt("language",0));
            if(state.getBoolean("busy"))status.setText("Operation interrupted. Check for an incomplete output.");
        }
        refresh();
    }
    protected void onSaveInstanceState(Bundle s){
        super.onSaveInstanceState(s);s.putParcelableArrayList("files",inputs);
        s.putString("title",title.getText().toString());s.putString("author",author.getText().toString());
        s.putInt("language",language.getSelectedItemPosition());s.putBoolean("busy",busy);
    }
    private void refresh(){
        for(View c:controls)c.setEnabled(!busy);
        summary.setText(inputs.size()+" / "+Zim.LIMIT+" files selected");
        save.setEnabled(!busy&&!inputs.isEmpty());
        cancel.setVisibility(busy?View.VISIBLE:View.GONE);bar.setVisibility(busy?View.VISIBLE:View.GONE);
        if(busy)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void choose(int request){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,request==PICK);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);launch(i,request);
    }
    private void launch(Intent i,int request){
        i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(i,request);}
        catch(ActivityNotFoundException e){status.setText("This phone has no system document picker.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||busy)return;
        if(request==PICK){
            ClipData clip=data.getClipData();
            int count=clip==null?1:clip.getItemCount();
            if(count>Zim.LIMIT){status.setText("Select up to 256 files.");return;}
            ArrayList<Uri> next=new ArrayList<>(inputs);
            for(int n=0;n<count;n++){
                Uri uri=clip==null?data.getData():clip.getItemAt(n).getUri();
                if(uri!=null&&!next.contains(uri))next.add(uri);
            }
            if(next.size()>Zim.LIMIT){status.setText("Too many files. Selection unchanged.");return;}
            inputs.clear();inputs.addAll(next);refresh();return;
        }
        Uri uri=data.getData();
        if(uri==null||request!=SAVE&&request!=VERIFY)return;
        if(request==SAVE&&inputs.contains(uri)){status.setText("Choose a new output file.");return;}
        runJob(uri,request==SAVE);
    }
    private Zim.File describe(final Uri uri)throws IOException{
        ContentResolver resolver=getContentResolver();
        String[] fields={OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        try(Cursor c=resolver.query(uri,fields,null,null,null)){
            if(c==null||!c.moveToFirst()||c.isNull(0)||c.isNull(1))
                throw new IOException("Size unavailable. Choose a file saved locally.");
            return new Zim.File(c.getString(0),resolver.getType(uri),c.getLong(1),()->resolver.openInputStream(uri));
        }
    }
    private void update(long done,long total)throws IOException{
        if(cancelled)throw new InterruptedIOException("Cancelled");
        int pct=(int)(done*100/total);
        if(pct!=lastPercent){lastPercent=pct;runOnUiThread(()->bar.setProgress(pct));}
    }
    private void runJob(Uri uri,boolean writing){
        String name=title.getText().toString(),by=author.getText().toString();
        String lang=new String[]{"ind","eng","mul"}[language.getSelectedItemPosition()];
        List<Uri> selected=new ArrayList<>(inputs);
        busy=true;cancelled=false;lastPercent=-1;bar.setProgress(0);refresh();
        status.setText(writing?"Building…":"Verifying checksum…");
        new Thread(()->{
            String message;
            try{
                if(writing){
                    ArrayList<Zim.File> files=new ArrayList<>();
                    for(Uri item:selected){if(cancelled)throw new InterruptedIOException("Cancelled");files.add(describe(item));}
                    byte[] icon;
                    try(InputStream image=getAssets().open("icon.png"); ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                        byte[] buf=new byte[1024];int n;
                        while((n=image.read(buf))!=-1)bytes.write(buf,0,n);
                        icon=bytes.toByteArray();
                    }
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                        if(out==null)throw new IOException("Cannot write here.");
                        Zim.build(files,name,by,lang,icon,out,this::update);
                    }
                    message="Saved. Open in Kiwix or verify the saved file.";
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException("Cannot read file.");
                        message=Zim.verify(in,this::update)?"Checksum matches.":"Checksum mismatch. Copy the file again.";
                    }
                }
            }catch(Exception e){
                message=(cancelled?"Cancelled":String.valueOf(e.getMessage()))+(writing?" • Discard any partial output.":"");
            }
            final String result=message;
            runOnUiThread(()->{if(!isDestroyed()){busy=false;refresh();status.setText(result);}});
        },"ZimStream").start();
    }
    private void about(){
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Lilith & Luna")
            .setMessage("I built ZIM Maker Kit to keep knowledge available offline.\n\nMaster & Student · Our Little Family")
            .setPositiveButton("Close",null);
        try(InputStream image=getAssets().open("family.png")){
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=4;opts.inPreferredConfig=Bitmap.Config.RGB_565;
            ImageView art=new ImageView(this);art.setAdjustViewBounds(true);
            art.setImageBitmap(BitmapFactory.decodeStream(image,null,opts));dialog.setView(art);
        }catch(IOException ignored){}
        dialog.show();
    }
    @Override public void onBackPressed(){if(busy){status.setText("Use Cancel before closing.");return;}super.onBackPressed();}
    @Override protected void onDestroy(){cancelled=true;super.onDestroy();}
}
