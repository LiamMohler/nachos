package nachos.threads;

import java.util.*;
import java.util.function.IntSupplier;
import nachos.machine.*;

/**
 * A <i>Future</i> is a convenient mechanism for using asynchonous
 * operations.
 */
public class Future {
    // going to need a lock and condition
    private final Lock lock;
    private final Condition condition;
    private int result;
    private boolean isCompleted; // flag to check if the function has completed

    /**
     * Instantiate a new <i>Future</i>.  The <i>Future</i> will invoke
     * the supplied <i>function</i> asynchronously in a KThread.  In
     * particular, the constructor should not block as a consequence
     * of invoking <i>function</i>.
     */
    public Future (IntSupplier function) {
        this.lock = new Lock();
        this.condition = new Condition(lock);
        this.isCompleted = false;

        // create and fork a new thread 
        // this will execute the function asynchronously
        // and store the result in the result variable
        new KThread(() -> {
            int value = function.getAsInt();
            lock.acquire();
            result = value;
            // it is completed
            isCompleted = true;
            // wake up any waiting threads
            condition.wakeAll();
            lock.release();
        }).fork();
    }

    /**
     * Return the result of invoking the <i>function</i> passed in to
     * the <i>Future</i> when it was created.  If the function has not
     * completed when <i>get</i> is invoked, then the caller is
     * blocked.  If the function has completed, then <i>get</i>
     * returns the result of the function.  Note that <i>get</i> may
     * be called any number of times (potentially by multiple
     * threads), and it should always return the same value.
     */
    public int get () {
        lock.acquire();
        while (!isCompleted) {
            // if the function has not completed, wait for it to complete
            condition.sleep(); 
        }

        
        // if the function has completed, return the result
        int value = result; 
        lock.release();
        return value;
    }
}
