package nz.co.fordwalls.hub;
public class FeedbackReportTest {
    public static void main(String[] args){
        String subject=FeedbackReport.subject("FW Launcher","Bug report");
        String body=FeedbackReport.body("FW Launcher","0.9.0-alpha","0.4.3-alpha","Bug report","Crash & freeze #1\nRepro + café","");
        String uri=FeedbackReport.mailto(subject,body);
        if(!uri.startsWith("mailto:jesse@fordwalls.co.nz?subject=")||!uri.contains("%26")||!uri.contains("%23")||!uri.contains("%2B")||!uri.contains("%0A")||!uri.contains("caf%C3%A9")||body.contains("Optional device details"))throw new AssertionError("encoding or privacy");
        if(!FeedbackReport.body("App","1","2","General feedback","Hello","Android test").contains("Optional device details: Android test"))throw new AssertionError("diagnostics");
        if(FeedbackReport.subject("App\nInjected","Bug report").contains("\n"))throw new AssertionError("header safety");
        System.out.println("Feedback email encoding and optional device details tests passed.");
    }
}
