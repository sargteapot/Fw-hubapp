package nz.co.fordwalls.hub;
import java.util.*;
final class AppSearch {
    static final List<String> ORDER=Arrays.asList("trackers","work","fun","vehicles","finance","utilities","other");
    static List<String> tags(Collection<String> raw){
        LinkedHashSet<String> good=new LinkedHashSet<>();
        if(raw!=null&&raw.size()<=12)for(String t:raw)if(t!=null&&t.matches("[a-z][a-z0-9-]{0,29}")&&!t.equals("all"))good.add(t);
        if(good.isEmpty())good.add("other");
        return new ArrayList<>(good);
    }
    static List<String> sections(Collection<String> tags){
        TreeSet<String> rest=new TreeSet<>(tags);rest.remove("all");
        List<String> out=new ArrayList<>();out.add("all");
        for(String t:ORDER)if(rest.remove(t))out.add(t);
        out.addAll(rest);return out;
    }
    static String label(String id){return id.substring(0,1).toUpperCase(Locale.ROOT)+id.substring(1).replace('-',' ');}
    static boolean matches(String name,String description,List<String> tags,String section,String query){
        if(!"all".equals(section)&&!tags.contains(section))return false;
        String hay=(name+" "+description+" "+String.join(" ",tags)+" "+String.join(" ",tags).replace('-',' ')).toLowerCase(Locale.ROOT);
        for(String word:query.toLowerCase(Locale.ROOT).trim().split("\\s+"))if(!hay.contains(word))return false;
        return true;
    }
}
