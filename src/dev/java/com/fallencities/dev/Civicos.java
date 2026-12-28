package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;

/** «clase com.fallencities.dev.Civicos», con tools/suelto.sh: hospitales, parques de bomberos y centros comerciales de cada metrópolis, sin servidor. */
public final class Civicos {
    public static void go() throws Exception {
        int cities = 0, noHospital = 0, fewFire = 0, malls = 0;
        for (int m = 0; m < 2; m++) {
            WorldPlan p = Offline.plan(20261222L + m * 7919L);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                Site q = p.siteAt(x, z);
                if (q == null || !q.mega() || q.pripyat()) continue;
                long t = System.nanoTime(); City c = p.cityAt(q); t = (System.nanoTime() - t) / 1000000; cities++;
                var h = new ArrayList<String>(); var f = new ArrayList<String>(); var mall = new StringBuilder();
                for (Lot l : c.lots) {
                    String size = (l.x1 - l.x0 + 1) + "x" + (l.z1 - l.z0 + 1) + "@" + l.x0 + "," + l.z0;
                    if (l.type.equals("hospital")) h.add(size);
                    if (l.type.equals("fire")) f.add(size);
                }
                for (Big b : c.bigs) if (b.type == com.fallencities.Struct.MALL) { malls++; mall.append((b.x1 - b.x0 + 1) + "x" + (b.z1 - b.z0 + 1) + "@" + b.x0 + "," + b.z0); }
                if (h.isEmpty()) noHospital++;
                if (f.size() < 2) fewFire++;
                System.out.println("DEV civicos " + c.name + " R" + c.R + " " + t + " ms: hospital " + h + " bomberos " + f + " mall " + mall);
            }
        }
        System.out.println("DEV civicos: " + cities + " metropolis, sin hospital " + noHospital + ", con menos de dos parques " + fewFire + ", con mall " + malls);
    }
}
