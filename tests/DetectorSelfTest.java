package com.roomlens.guard;
import java.util.Arrays;
import java.util.List;
/** Dependency-free synthetic tests that can be run with a standard JDK. */
public class DetectorSelfTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args){
      int w=120,h=100;int[] a=new int[w*h];Arrays.fill(a,0x202020);
      check(PointDetector.find(a,w,h,0,50).isEmpty(),"empty field");
      for(int y=40;y<43;y++)for(int x=40;x<43;x++)a[y*w+x]=0xffffff;
      List<PointDetector.Point> p=PointDetector.find(a,w,h,0,50);
      check(p.size()==1&&Math.abs(p.get(0).x-41)<.01,"small glint");
      for(int y=10;y<45;y++)for(int x=70;x<105;x++)a[y*w+x]=0xffffff;
      check(PointDetector.find(a,w,h,0,50).size()==1,"reject large light");
      check(PointDetector.find(a,w,h,2,50).isEmpty(),"visual manual mode");
      check(PointDetector.track(p,p,9).get(0).hits==2,"track stability");
      Arrays.fill(a,0x202020);for(int y=20;y<23;y++)for(int x=20;x<23;x++)a[y*w+x]=0xffa0ff;
      check(PointDetector.find(a,w,h,1,50).size()==1,"night clue");
      Arrays.fill(a,0xf9f9f9);check(PointDetector.find(a,w,h,0,100).isEmpty(),"uniform bright field");
      System.out.println("PASS: seven visible-point detector tests");
    }
}
