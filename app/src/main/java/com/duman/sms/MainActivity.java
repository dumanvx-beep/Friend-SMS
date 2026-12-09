package com.duman.sms;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final int BG = Color.rgb(13,15,17), PANEL = Color.rgb(25,29,31), GREEN = Color.rgb(190,255,0);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout root, list;
    private EditText search;
    private TextView status;
    private final List<SmsItem> items = new ArrayList<>();
    private String filter = "";

    static class SmsItem {
        long id; String address, name, body, date;
        SmsItem(long i,String a,String n,String b,String d){id=i;address=a;name=n;body=b;date=d;}
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                status.setText("برای فعال‌شدن کامل، Friend SMS را پیام‌رسان پیش‌فرض کن.");
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_SMS), 77);
            } else checkAndLoad();
        } else checkAndLoad();
    }

    private void buildUi() {
        root = new LinearLayout(this); root.setOrientation(1); root.setPadding(18,18,18,12); root.setBackgroundColor(BG);
        TextView title = new TextView(this); title.setText("Friend  SMS"); title.setTextColor(GREEN); title.setTextSize(25); title.setTypeface(null,Typeface.BOLD);
        root.addView(title,new LinearLayout.LayoutParams(-1,-2));
        TextView sub = new TextView(this); sub.setText("پیام‌رسان شخصی"); sub.setTextColor(Color.LTGRAY); sub.setTextSize(12); root.addView(sub);
        search = new EditText(this); search.setSingleLine(true); search.setHint("جست‌وجوی نام یا شماره"); search.setHintTextColor(Color.GRAY); search.setTextColor(Color.WHITE); search.setBackgroundColor(PANEL);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1,52); sp.setMargins(0,16,0,10); root.addView(search,sp);
        status = new TextView(this); status.setTextColor(GREEN); status.setTextSize(12); root.addView(status);
        ScrollView scroll = new ScrollView(this); list = new LinearLayout(this); list.setOrientation(1); scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button compose = new Button(this); compose.setText("＋ پیام جدید"); compose.setTextColor(BG); compose.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN)); root.addView(compose);
        compose.setOnClickListener(v -> composeDialog());
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){filter=s.toString().toLowerCase(); render();} public void afterTextChanged(Editable e){}});
        setContentView(root);
    }

    private void checkAndLoad() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_SMS,Manifest.permission.READ_CONTACTS,Manifest.permission.SEND_SMS}, 10);
        } else loadMessages();
    }
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d); if(r==77) checkAndLoad();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g); if(r==10) { boolean ok = g.length > 0; for (int grant : g) ok &= grant == PackageManager.PERMISSION_GRANTED; if(ok) loadMessages(); else status.setText("برای نمایش پیامک‌ها، مجوزهای لازم را فعال کن و Friend SMS را پیام‌رسان پیش‌فرض قرار بده."); }}

    private void loadMessages() {
        status.setText("در حال بارگذاری پیامک‌ها…");
        worker.execute(() -> {
            List<SmsItem> fresh = new ArrayList<>();
            Cursor c = null;
            try {
                c = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                    new String[]{Telephony.Sms._ID,Telephony.Sms.ADDRESS,Telephony.Sms.BODY,Telephony.Sms.DATE},
                    null,null,Telephony.Sms.DATE+" DESC");
                if(c != null) while(c.moveToNext()) {
                    long id=c.getLong(0); String addr=c.getString(1); String body=c.getString(2); long dt=c.getLong(3);
                    String name=lookupName(addr);
                    if(name.isEmpty()) continue; // نمایش فقط پیامک شماره‌های ذخیره‌شده در مخاطبین
                    fresh.add(new SmsItem(id,addr==null?"":addr,name,body==null?"":body,android.text.format.DateFormat.format("MM/dd  HH:mm",dt).toString()));
                }
            } catch(Exception e) {
                runOnUiThread(() -> status.setText("خطا در خواندن پیامک‌ها؛ مجوز و پیش‌فرض‌بودن برنامه را بررسی کن."));
            } finally { if(c!=null)c.close(); }
            runOnUiThread(() -> { items.clear(); items.addAll(fresh); status.setText(fresh.size()+" پیامک"); render(); });
        });
    }
    private String lookupName(String number) {
        if(number==null || number.isEmpty()) return "";
        Cursor c=null;
        try {
            Uri u=Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
            c=getContentResolver().query(u,new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},null,null,null);
            if(c!=null && c.moveToFirst()) return c.getString(0);
        } catch(Exception ignored) {} finally {if(c!=null)c.close();}
        return "";
    }
    private void render() {
        if(list==null)return; list.removeAllViews();
        for(SmsItem it:items) {
            String who=it.name.isEmpty()?it.address:it.name;
            if(!who.toLowerCase().contains(filter) && !it.address.toLowerCase().contains(filter) && !it.body.toLowerCase().contains(filter)) continue;
            LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(14,12,14,12); card.setBackgroundColor(PANEL);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.setMargins(0,5,0,5); list.addView(card,cp);
            TextView n=new TextView(this); n.setText(who+"     "+it.date); n.setTextColor(GREEN); n.setTextSize(16); n.setTypeface(null,Typeface.BOLD); card.addView(n);
            TextView b=new TextView(this); b.setText(it.body); b.setTextColor(Color.WHITE); b.setTextSize(14); b.setMaxLines(3); card.addView(b);
            b.setOnClickListener(v -> { android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE); cm.setPrimaryClip(android.content.ClipData.newPlainText("message",it.body)); toast("متن پیام کپی شد."); });
            card.setOnClickListener(v -> conversation(it.address,who));
            card.setOnLongClickListener(v -> { android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE); cm.setPrimaryClip(android.content.ClipData.newPlainText("message",it.body)); toast("متن پیام کپی شد."); return true; });
        }
        if(list.getChildCount()==0){TextView empty=new TextView(this); empty.setText(items.isEmpty()?"پیامکی از مخاطبین ذخیره‌شده پیدا نشد.":"موردی پیدا نشد."); empty.setTextColor(Color.LTGRAY); empty.setGravity(Gravity.CENTER); empty.setPadding(8,40,8,40); list.addView(empty);}
    }
    private void conversation(String number,String name) {
        EditText input=new EditText(this); input.setTextColor(Color.WHITE); input.setHintTextColor(Color.GRAY); input.setHint("متن پیام");
        new AlertDialog.Builder(this).setTitle(name+"  ("+number+")").setView(input)
            .setPositiveButton("ارسال",(d,w)->send(number,input.getText().toString()))
            .setNeutralButton("کپی شماره",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("number",number));})
            .setNegativeButton("بستن",null).show();
    }
    private void composeDialog() {
        LinearLayout box=new LinearLayout(this); box.setOrientation(1); box.setPadding(8,4,8,4);
        EditText number=new EditText(this); number.setHint("شماره گیرنده"); number.setInputType(3);
        EditText body=new EditText(this); body.setHint("متن پیام");
        box.addView(number); box.addView(body);
        new AlertDialog.Builder(this).setTitle("پیام جدید").setView(box).setPositiveButton("ارسال",(d,w)->send(number.getText().toString(),body.getText().toString())).setNegativeButton("لغو",null).show();
    }
    private void send(String number,String body) {
        if(number.trim().isEmpty()||body.trim().isEmpty()){toast("شماره و متن پیام را وارد کن.");return;}
        if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED){toast("مجوز ارسال پیامک داده نشده.");return;}
        worker.execute(()->{try { SmsManager.getDefault().sendTextMessage(number,null,body,null,null);
                ContentValues sent = new ContentValues(); sent.put(Telephony.Sms.ADDRESS, number); sent.put(Telephony.Sms.BODY, body); sent.put(Telephony.Sms.DATE, System.currentTimeMillis()); sent.put(Telephony.Sms.READ, 1); sent.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT);
                getContentResolver().insert(Telephony.Sms.CONTENT_URI, sent);
                runOnUiThread(()->{toast("پیام برای ارسال ثبت شد.");loadMessages();}); } catch(Exception e){runOnUiThread(()->toast("ارسال ناموفق بود: "+e.getMessage()));}});
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdown();}
}
