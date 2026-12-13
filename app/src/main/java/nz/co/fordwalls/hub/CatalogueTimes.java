package nz.co.fordwalls.hub;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class CatalogueTimes {
    static long publishedMillis(long seconds){return seconds>0&&seconds<=Long.MAX_VALUE/1000L?seconds*1000L:0;}
    static String format(long millis){return millis<=0?"Not yet recorded":new SimpleDateFormat("d MMM, HH:mm",Locale.getDefault()).format(new Date(millis));}
}
