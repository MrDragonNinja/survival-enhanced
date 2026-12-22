package com.mrdragon.enhancedminecraft;

import java.util.Arrays;

public final class KingdomTreasury {
    final long[] balance = new long[3];
    final double[] debt = new double[3];
    final double[] accrued = new double[3];
    double elapsed;
    double overdue;

    KingdomTreasury copy() {
        KingdomTreasury result = new KingdomTreasury();
        result.restore(this);
        return result;
    }

    void restore(KingdomTreasury other) {
        System.arraycopy(other.balance, 0, balance, 0, 3);
        System.arraycopy(other.debt, 0, debt, 0, 3);
        System.arraycopy(other.accrued, 0, accrued, 0, 3);
        elapsed = other.elapsed;
        overdue = other.overdue;
    }

    boolean unpaid() {
        return Arrays.stream(debt).anyMatch(value -> value >= 1 - 1e-9);
    }

    void settle() {
        for (int i = 0; i < 3; i++) {
            long payment = Math.min(balance[i], (long)Math.floor(debt[i] + 1e-9));
            balance[i] -= payment;
            debt[i] = Math.max(0, debt[i] - payment);
        }
        if (!unpaid()) overdue = 0;
    }

    void advance(double seconds, double interval, double[] rates) {
        while (seconds > 0) {
            double step = Math.min(seconds, Math.max(0, interval - elapsed));
            if (unpaid()) overdue += step;
            for (int i = 0; i < 3; i++) accrued[i] += rates[i] * step / interval;
            elapsed += step;
            seconds -= step;
            if (elapsed >= interval - 1e-7) {
                for (int i = 0; i < 3; i++) {
                    debt[i] += accrued[i];
                    accrued[i] = 0;
                }
                elapsed = 0;
                settle();
            }
        }
    }
}
