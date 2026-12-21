package com.roomlens.guard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Finds small, high-contrast visible light points. Never classifies a device as a camera. */
public final class PointDetector {
    public static final int LENS=0, NIGHT=1, VISUAL=2;
    public static final class Point {
        public final float x,y,r,score;
        public final int hits;
        public Point(float x,float y,float r,float score,int hits){this.x=x;this.y=y;this.r=r;this.score=score;this.hits=hits;}
    }
    public static List<Point> find(int[] rgb,int w,int h,int mode,int sensitivity) {
        ArrayList<Point> out = new ArrayList<>();
        if(w<12||h<12||rgb.length<w*h||mode==VISUAL)return out;
        int n=w*h,stride=w+1,s=Math.max(0,Math.min(100,sensitivity));
        int threshold=mode==NIGHT?Math.round(230-s*.70f):Math.round(245-s*.65f);
        int contrast=mode==NIGHT?Math.round(65-s*.36f):Math.round(78-s*.45f);
        int[] val=new int[n],integral=new int[stride*(h+1)],queue=new int[n];
        boolean[] mask=new boolean[n],seen=new boolean[n];
        for(int y=0;y<h;y++){
            int row=0;
            for(int x=0;x<w;x++){
                int i=y*w+x,c=rgb[i],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
                int luma=Math.round(.299f*r+.587f*g+.114f*b);
                boolean violet=b>g+22&&r>g+13;
                int v=mode==NIGHT&&violet?Math.round(.7f*max+.3f*luma):luma;
                val[i]=v;row+=v;
                integral[(y+1)*stride+x+1]=integral[y*stride+x+1]+row;
                mask[i]=v>=threshold&&(mode!=NIGHT||violet||max-min<60);
            }
        }
        int maxSize=Math.max(8,Math.round(Math.min(w,h)*.095f)),maxArea=Math.max(20,Math.round(n*.0019f));
        for(int i=0;i<n;i++){
            if(!mask[i]||seen[i])continue;
            int head=0,tail=1,x0=w,x1=0,y0=h,y1=0,sum=0,peak=0;float sx=0,sy=0;
            queue[0]=i;seen[i]=true;
            while(head<tail){
                int p=queue[head++],x=p%w,y=p/w;
                x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);sx+=x;sy+=y;sum+=val[p];peak=Math.max(peak,val[p]);
                if(x>0)tail=add(queue,tail,p-1,mask,seen);
                if(x+1<w)tail=add(queue,tail,p+1,mask,seen);
                if(y>0)tail=add(queue,tail,p-w,mask,seen);
                if(y+1<h)tail=add(queue,tail,p+w,mask,seen);
            }
            int bw=x1-x0+1,bh=y1-y0+1;
            if(tail<2||tail>maxArea||bw>maxSize||bh>maxSize||x0==0||y0==0||x1==w-1||y1==h-1)continue;
            int pad=Math.max(5,Math.round(Math.max(bw,bh)*1.2f)),ax=Math.max(0,x0-pad),ay=Math.max(0,y0-pad),bx=Math.min(w-1,x1+pad),by=Math.min(h-1,y1+pad);
            int area=(bx-ax+1)*(by-ay+1)-bw*bh;
            if(area<=0)continue;
            float surround=(boxSum(integral,stride,ax,ay,bx,by)-boxSum(integral,stride,x0,y0,x1,y1))/(float)area;
            float delta=sum/(float)tail-surround;
            if(delta<contrast||peak-surround<contrast+8)continue;
            out.add(new Point(sx/tail,sy/tail,Math.max(4,Math.max(bw,bh)*.6f+3),delta,1));
        }
        out.sort(Comparator.comparingDouble((Point p)->p.score).reversed());
        if(out.size()>10)return new ArrayList<>(out.subList(0,10));
        return out;
    }
    private static int boxSum(int[] integral,int stride,int x0,int y0,int x1,int y1){
        return integral[(y1+1)*stride+x1+1]-integral[y0*stride+x1+1]-integral[(y1+1)*stride+x0]+integral[y0*stride+x0];
    }
    private static int add(int[] q,int tail,int p,boolean[] mask,boolean[] seen){if(mask[p]&&!seen[p]){seen[p]=true;q[tail++]=p;}return tail;}
    public static List<Point> track(List<Point> previous,List<Point> current,float dist){
        boolean[] used=new boolean[previous.size()];List<Point> out=new ArrayList<>();
        for(Point p:current){int best=-1;float d2=dist*dist;for(int i=0;i<previous.size();i++){Point q=previous.get(i);float dx=q.x-p.x,dy=q.y-p.y,d=dx*dx+dy*dy;if(!used[i]&&d<d2){best=i;d2=d;}}
            if(best>=0){used[best]=true;out.add(new Point(p.x,p.y,p.r,p.score,Math.min(6,previous.get(best).hits+1)));}else out.add(p);
        }return out;
    }
}
