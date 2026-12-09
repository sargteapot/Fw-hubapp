package nz.co.fordwalls.hub;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

final class FeedbackReport {
    static final String ADDRESS="jesse@fordwalls.co.nz";
    static final String[] TYPES={"Bug report","Feature request","General feedback"};
    static String singleLine(String s){return s==null?"":s.replace('\r',' ').replace('\n',' ').trim();}
    static String subject(String app,String type){return "[FW Feedback] "+singleLine(app)+" - "+singleLine(type);}
    static String body(String app,String installed,String hub,String type,String description,String device){
        return "Application: "+singleLine(app)+"\nInstalled version: "+singleLine(installed)+"\nFW Hub version: "+singleLine(hub)+"\nFeedback type: "+singleLine(type)+"\n\n"+description.trim()+(device.isEmpty()?"":"\n\nOptional device details: "+singleLine(device))+"\n";
    }
    static String encode(String s){try{return URLEncoder.encode(s,StandardCharsets.UTF_8.name()).replace("+","%20");}catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}}
    static String mailto(String subject,String body){return "mailto:"+ADDRESS+"?subject="+encode(subject)+"&body="+encode(body);}
}
