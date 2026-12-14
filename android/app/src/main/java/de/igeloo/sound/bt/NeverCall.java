// Übernommen aus CAPod (github.com/d4rken-org/capod, GPL-3.0).
package de.igeloo.sound.bt;

import androidx.annotation.Keep;

/** a() und b() müssen im ART-Methodenarray direkt nebeneinander liegen. */
@Keep
class NeverCall {
    private static void a() { throw new RuntimeException(); }
    private static void b() { throw new RuntimeException(); }
}