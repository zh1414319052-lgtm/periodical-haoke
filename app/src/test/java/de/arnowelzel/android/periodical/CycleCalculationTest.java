package de.arnowelzel.android.periodical;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

/**
 * Unit tests for cycle statistics and prediction helpers.
 */
public class CycleCalculationTest {

    @Test
    public void medianCalculationHandlesOddEvenAndEmptyLists() {
        assertEquals(0, PeriodicalDatabase.computeMedian(Collections.emptyList()));
        assertEquals(28, PeriodicalDatabase.computeMedian(Collections.singletonList(28)));
        assertEquals(29, PeriodicalDatabase.computeMedian(Arrays.asList(35, 26, 29)));
        assertEquals(29, PeriodicalDatabase.computeMedian(Arrays.asList(26, 28, 30, 40)));
        assertEquals(29, PeriodicalDatabase.computeMedian(Arrays.asList(28, 29)));
    }

    @Test
    public void futureOvulationUsesAverageCycleNotLastCycle() {
        assertEquals(14, PeriodicalDatabase.computeFutureOvulationDay(28, 14));
        assertEquals(16, PeriodicalDatabase.computeFutureOvulationDay(30, 14));
    }

    @Test
    public void predictedCyclesClampedToSafeRange() {
        assertEquals(2, PeriodicalDatabase.clampPredictedCycles(0));
        assertEquals(2, PeriodicalDatabase.clampPredictedCycles(2));
        assertEquals(3, PeriodicalDatabase.clampPredictedCycles(3));
        assertEquals(6, PeriodicalDatabase.clampPredictedCycles(6));
        assertEquals(6, PeriodicalDatabase.clampPredictedCycles(20));
    }
}
