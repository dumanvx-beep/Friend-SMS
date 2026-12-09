package com.duman.sms;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.SmsMessage;
public class SmsReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context, Intent intent) {
  if(!Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(intent.getAction())) return;
  SmsMessage[] msgs=Telephony.Sms.Intents.getMessagesFromIntent(intent);
  if(msgs==null||msgs.length==0)return;
  String address=msgs[0].getOriginatingAddress(); StringBuilder body=new StringBuilder(); long date=msgs[0].getTimestampMillis();
  for(SmsMessage m:msgs) if(m!=null) body.append(m.getMessageBody());
  ContentValues v=new ContentValues(); v.put(Telephony.Sms.ADDRESS,address); v.put(Telephony.Sms.BODY,body.toString()); v.put(Telephony.Sms.DATE,date); v.put(Telephony.Sms.READ,0); v.put(Telephony.Sms.TYPE,Telephony.Sms.MESSAGE_TYPE_INBOX);
  try { context.getContentResolver().insert(Telephony.Sms.CONTENT_URI,v); } catch(Exception ignored) {}
 }
}
