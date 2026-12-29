package atlas;

import java.util.*;
import static atlas.TimingConfig.DEFAULT;

public final class Checks {
    static double[] run(TimingConfig c, double... scores) {
        List<ScoredPhase> phases = new ArrayList<>();
        for (int i=0; i<scores.length; i++) phases.add(new ScoredPhase("P"+i, scores[i]));
        return Allocator.allocate(phases,c);
    }

    static void near(double a, double b) {
        if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(a-b)>1e-6)
            throw new AssertionError(a + " differs from " + b);
    }

    static void example(String id, TimingConfig c, double[] scores, double... expected) {
        double[] actual = run(c,scores);
        if (actual.length != expected.length) throw new AssertionError(id);
        for(int i=0;i<actual.length;i++) near(actual[i],expected[i]);
        System.out.println(id+" "+Arrays.toString(actual));
    }

    static void reject(Runnable test) {
        try { test.run(); } catch (IllegalArgumentException ok) { return; }
        throw new AssertionError("Invalid input was accepted");
    }

    static void examples() {
        example("T01",DEFAULT,new double[]{1,1,1,1},25,25,25,25);
        example("T02",DEFAULT,new double[4],25,25,25,25);
        example("T03",DEFAULT,new double[]{97,1,1,1},55,15,15,15);
        example("T04",DEFAULT,new double[]{35,25,20,20},35,25,20,20);
        example("T05",DEFAULT,new double[]{1,0},80,30);
        example("T06",DEFAULT,new double[]{1,2,3,4,5,6},15,15,15,15,15,15);
        example("T10 allocation",DEFAULT,new double[]{28,10,18,8},42.5,15.178571,27.321429,15);
        var custom = new TimingConfig(120,5,15,40);
        example("T15",custom,new double[]{70,14,11,5},40,25.2,19.8,15);
        example("T16",DEFAULT,new double[]{1e308,1e308},55,55);
        example("T17",DEFAULT,new double[]{10,0,10,10},85.0/3,15,85.0/3,85.0/3);
        example("T18",custom,new double[]{1e308,1e-100,0,0},40,30,15,15);
        example("decimal boundary",new TimingConfig(.3,0,.1,1),new double[]{1,1,1},.1,.1,.1);
    }

    static void invalid() {
        for(int n : new int[]{0,1,7}) reject(() -> run(DEFAULT,new double[n]));
        for(double v : new double[]{-1,Double.NaN,Double.POSITIVE_INFINITY}) {
            reject(() -> new TimingConfig(v,5,15,80));
            reject(() -> new TimingConfig(120,v,15,80));
            reject(() -> new TimingConfig(120,5,v,80));
            reject(() -> new TimingConfig(120,5,15,v));
            reject(() -> run(DEFAULT,1,v));
        }
        reject(() -> new TimingConfig(0,0,0,1));
        reject(() -> new TimingConfig(120,5,20,10));
        reject(() -> new ScoredPhase(" ",0));
        reject(() -> Allocator.allocate(null,DEFAULT));
        reject(() -> Allocator.allocate(Arrays.asList(new ScoredPhase("N",1),null),DEFAULT));
        reject(() -> Allocator.allocate(List.of(new ScoredPhase("North",1),
                new ScoredPhase("north ",2)),DEFAULT));
        System.out.println("T07-T09 input checks passed");
    }

    static void properties() {
        Random r = new Random(20261229);
        for (int trial=0; trial<20000; trial++) {
            int n=2+r.nextInt(9);
            double lo=r.nextInt(20),hi=lo+1+r.nextInt(60);
            var c=new TimingConfig(n*(5+lo+r.nextDouble()*(hi-lo)),5,lo,hi);
            double[] p=new double[n];
            for(int i=0;i<n;i++) p[i]=r.nextInt(5)==0 ? 0 : r.nextInt(1000);
            List<ScoredPhase> shuffled=new ArrayList<>();
            for(int i=0;i<n;i++) shuffled.add(new ScoredPhase("P"+i,p[i]));
            Collections.shuffle(shuffled,r);
            double[] g=run(c,p), permuted=Allocator.allocate(shuffled,c);
            double[] scaled=run(c,Arrays.stream(p).map(x -> 10*x).toArray());
            double[] raised=p.clone();
            raised[0]+=1;
            if(run(c,raised)[0]+1e-6<g[0]) throw new AssertionError("monotonicity");
            near(Arrays.stream(g).sum()+5*n,c.cycle());
            for(int i=0;i<n;i++) {
                near(g[i],scaled[i]);
                near(g[Integer.parseInt(shuffled.get(i).label().substring(1))],permuted[i]);
                if(g[i]<lo-1e-6 || g[i]>hi+1e-6) throw new AssertionError("bounds");
                for(int j=0;j<n;j++) if(p[i]>p[j] && g[i]+1e-6<g[j])
                    throw new AssertionError("order");
            }
        }
        System.out.println("20000 seeded scenarios passed");
    }

    public static void main(String[] args) {
        invalid(); examples(); properties();
    }
}
