package com.roomlens.guard;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class PointDetectorTest {
    int w=120,h=100;
    int[] frame(int bg){int[] f=new int[w*h];Arrays.fill(f,bg);return f;}
    void box(int[] f,int x,int y,int ww,int hh,int color){for(int j=y;j<y+hh;j++)for(int i=x;i<x+ww;i++)f[j*w+i]=color;}
    @Test public void uniformAndLargeLightsAreRejected(){
        int[] f=frame(0x202020);assertEquals(0,PointDetector.find(f,w,h,0,50).size());
        box(f,30,20,35,35,0xffffff);assertEquals(0,PointDetector.find(f,w,h,0,50).size());
        assertEquals(0,PointDetector.find(frame(0xf9f9f9),w,h,0,100).size());
    }
    @Test public void smallWhiteGlintIsLocated(){
        int[] f=frame(0x202020);box(f,40,40,3,3,0xffffff);
        var p=PointDetector.find(f,w,h,PointDetector.LENS,50);
        assertEquals(1,p.size());assertEquals(41,p.get(0).x,.01f);assertEquals(41,p.get(0).y,.01f);
        assertEquals(0,PointDetector.find(f,w,h,PointDetector.VISUAL,50).size());
    }
    @Test public void nightPointAndTracking(){
        int[] f=frame(0x202020);box(f,20,20,3,3,0xffa0ff);
        List<PointDetector.Point> p=PointDetector.find(f,w,h,PointDetector.NIGHT,50);
        assertEquals(1,p.size());var tracked=PointDetector.track(p,p,10);
        assertEquals(2,tracked.get(0).hits);
        assertEquals(0,PointDetector.track(tracked,List.of(),10).size());
    }
}
