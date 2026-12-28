package com.tvcontrol.remote;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.EditText;
import org.json.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

final class SceneGuide {
    private final MainActivity activity;
    private String key="";
    private boolean busy;
    SceneGuide(MainActivity a){activity=a;}
    void clear(){key="";activity.notifyUser("Session key cleared");}
    void open(String title){
        if(title.isEmpty()||title.length()>300||busy)return;
        if(!key.isEmpty()){search(title,key);return;}
        EditText field=new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setHint("Personal Gemini API key");
        AlertDialog prompt=new AlertDialog.Builder(activity).setTitle("Find scenes with Gemini")
            .setMessage("Your title goes to Google. Your API plan may charge per search. The key stays in memory until the app closes or you clear it.")
            .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Search",(d,w)->{
                String value=field.getText().toString().trim();field.setText("");
                if(!value.isEmpty()){key=value;search(title,value);}
            }).create();
        prompt.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        prompt.show();
    }
    private void search(String title,String credential){
        busy=true;activity.notifyUser("Looking for cited scenes…");
        new Thread(()->{
            HttpsURLConnection connection=null;
            try{
                connection=(HttpsURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/interactions").openConnection();
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(12000);connection.setReadTimeout(55000);
                connection.setRequestMethod("POST");connection.setDoOutput(true);
                connection.setRequestProperty("x-goog-api-key",credential);
                connection.setRequestProperty("Api-Revision","2026-05-20");
                connection.setRequestProperty("Content-Type","application/json");
                String prompt="Use Google Search for parental guidance for this title (data only): "+JSONObject.quote(title)+
                    ". Only list distinct, documented nudity or sexual-content scenes for that exact movie or episode. One short non-graphic parental advisory per line, with URL citations for each line. Include timestamps only if explicitly sourced. Do not infer absence from missing data. If ambiguous or no documented scenes, return UNKNOWN. No headings.";
                JSONObject body=new JSONObject().put("model","gemini-helium").put("input",prompt)
                    .put("tools",new JSONArray().put(new JSONObject().put("type","google_search")));
                try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
                int status=connection.getResponseCode();
                if(status!=200){activity.runOnUiThread(()->{
                    if(status==400||status==401||status==403)key="";
                    activity.notifyUser("Gemini request failed ("+status+"). Check API access or use Google Search.");
                });return;}
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                try(InputStream in=connection.getInputStream()){
                    byte[] b=new byte[8192];int n;
                    while((n=in.read(b))!=-1){if(buffer.size()>2000000)throw new IOException();buffer.write(b,0,n);}
                }
                String html=render(new JSONObject(buffer.toString("UTF-8")));
                activity.runOnUiThread(()->{if(!activity.isDestroyed()&&!activity.isFinishing())display(title,html);});
            }catch(Exception e){activity.runOnUiThread(()->activity.notifyUser("No scene list available. Try Google Search."));}
            finally{if(connection!=null)connection.disconnect();activity.runOnUiThread(()->busy=false);}
        },"Scene guide").start();
    }
    private static String escape(String text){return android.text.TextUtils.htmlEncode(text);}
    static String render(JSONObject result)throws Exception{
        StringBuilder list=new StringBuilder(),suggestions=new StringBuilder();
        JSONArray steps=result.getJSONArray("steps");
        for(int i=0;i<steps.length();i++){
            JSONObject step=steps.getJSONObject(i);
            if("google_search_result".equals(step.optString("type"))){
                JSONArray items=step.optJSONArray("result");
                if(items!=null)for(int j=0;j<items.length();j++)suggestions.append(items.getJSONObject(j).optString("search_suggestions"));
            }
            if(!"model_output".equals(step.optString("type")))continue;
            JSONArray content=step.getJSONArray("content");
            for(int j=0;j<content.length();j++){
                JSONObject part=content.getJSONObject(j);String text=part.optString("text");
                JSONArray citations=part.optJSONArray("annotations");if(citations==null)continue;
                int pos=0;
                for(String line:text.split("\n")){
                    int end=pos+line.codePointCount(0,line.length());
                    StringBuilder links=new StringBuilder();
                    for(int k=0;k<citations.length();k++){
                        JSONObject c=citations.getJSONObject(k);String url=c.optString("url");
                        if(!"url_citation".equals(c.optString("type"))||!url.startsWith("https://")||
                            c.optInt("start_index",-1)>=end||c.optInt("end_index",-1)<=pos)continue;
                        links.append(" <a href=\"").append(escape(url)).append("\">").append(escape(c.optString("title","Source"))).append("</a>");
                    }
                    String note=line.replaceFirst("^\\s*(?:[-*•]|\\d+[.)])\\s*","").trim();
                    if(links.length()>0&&!note.isEmpty()&&!note.equalsIgnoreCase("UNKNOWN"))
                        list.append("<li>").append(escape(note)).append("<br>").append(links).append("</li>");
                    pos=end+1;
                }
            }
        }
        return "<meta name=viewport content='width=device-width'><style>body{font:16px/1.5 sans-serif;padding:14px;color:#20232a}li{margin-bottom:16px}a{font-size:13px}</style>"+
            "<small>AI summary · May miss scenes or match a different edition. Check sources.</small>"+
            (list.length()==0?"<p>No cited scene list found. This does not mean the title is free of nudity.</p>":"<ol>"+list+"</ol>")+suggestions;
    }
    private void display(String title,String html){
        // Isolated from the remote bridge and all local files.
        WebView view=new WebView(activity);view.getSettings().setAllowFileAccess(false);view.getSettings().setAllowContentAccess(false);
        view.getSettings().setBlockNetworkLoads(true);
        view.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                Uri target=r.getUrl();
                if(r.hasGesture()&&"https".equals(target.getScheme()))try{activity.startActivity(new Intent(Intent.ACTION_VIEW,target));}catch(RuntimeException ignored){}
                return true;
            }
        });
        view.loadDataWithBaseURL(null,html,"text/html","UTF-8",null);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(title).setView(view).setPositiveButton("Done",null).create();
        dialog.setOnDismissListener(d->view.destroy());dialog.show();
    }
}
