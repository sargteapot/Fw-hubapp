package nz.co.fordwalls.hub;
import java.util.Locale;
import java.util.TimeZone;
public class CatalogueTimesTest {
    public static void main(String[] args){
        Locale.setDefault(Locale.ENGLISH);
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Auckland"));
        long sequence=java.time.Instant.parse("2026-12-13T20:39:00Z").getEpochSecond();
        long published=CatalogueTimes.publishedMillis(sequence);
        long checked=published+120000L;
        if(!"14 Dec, 09:39".equals(CatalogueTimes.format(published)))throw new AssertionError("publication time");
        if(!"14 Dec, 09:41".equals(CatalogueTimes.format(checked)))throw new AssertionError("check time");
        if(!"Not yet recorded".equals(CatalogueTimes.format(0)))throw new AssertionError("unknown");
        if(CatalogueTimes.publishedMillis(-1)!=0||CatalogueTimes.publishedMillis(Long.MAX_VALUE)!=0)throw new AssertionError("invalid timestamp");
        System.out.println("Catalogue timestamp tests passed");
    }
}
