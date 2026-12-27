package com.marketihale;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Oyuncu basina isimli bekleme sureleri. */
public class Cooldowns {

    private final Map<String, Long> map = new ConcurrentHashMap<>();

    /** Kalan sure (ms). 0 = serbest. Sayaci baslatmaz. */
    public long remaining(UUID id, String key) {
        Long until = map.get(id + ":" + key);
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        return left > 0 ? left : 0;
    }

    public void start(UUID id, String key, long ms) {
        if (ms > 0) map.put(id + ":" + key, System.currentTimeMillis() + ms);
    }

    /** Serbestse sayaci baslatip 0 doner, degilse kalan sureyi doner. */
    public long hit(UUID id, String key, long ms) {
        long left = remaining(id, key);
        if (left > 0) return left;
        start(id, key, ms);
        return 0;
    }

    public void clear(UUID id) {
        String prefix = id + ":";
        Iterator<String> it = map.keySet().iterator();
        while (it.hasNext()) if (it.next().startsWith(prefix)) it.remove();
    }
}
