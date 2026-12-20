package com.tyxy.agent;

public class Jitter {

    public static void sleep(long min, long max) {
        long d = min;
        if (max > min) {
            d = min + (long) (Math.random() * (max - min));
        }
        try {
            Thread.sleep(d);
        } catch (Throwable t) {
        }
    }

    public static long between(long min, long max) {
        if (max <= min) {
            return min;
        }
        return min + (long) (Math.random() * (max - min));
    }
}
