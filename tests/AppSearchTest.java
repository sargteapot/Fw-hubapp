package nz.co.fordwalls.hub;
import java.util.*;
public class AppSearchTest {
    public static void main(String[] args){
        List<String> tags=AppSearch.tags(Arrays.asList("work","trackers","work"));
        if(!AppSearch.matches("FW Timesheets","Shift hours",tags,"work","SHIFT fw")||!AppSearch.matches("FW Timesheets","Shift hours",tags,"trackers","hours")||AppSearch.matches("FW Timesheets","Shift hours",tags,"fun","")||AppSearch.matches("FW Timesheets","Shift hours",tags,"all","fuel"))throw new AssertionError("search");
        if(!AppSearch.tags(Arrays.asList("all","BAD","<script>")).equals(Arrays.asList("other")))throw new AssertionError("fallback");
        if(!AppSearch.sections(Arrays.asList("work","trackers","new-tools")).equals(Arrays.asList("all","trackers","work","new-tools")))throw new AssertionError("dynamic sections");
        System.out.println("Multi-category catalogue search tests passed");
    }
}
