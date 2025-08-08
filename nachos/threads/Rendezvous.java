package nachos.threads;

import nachos.machine.*;

/**
 * A <i>Rendezvous</i> allows threads to synchronously exchange values.
 */
public class Rendezvous {
    // lock used for synchronization
    private final Lock lock; 
    // condition variable for waiting threads
    private final Condition condition;
    // variables to manage waiting threads
    private boolean isWaiting; 
    private int waitingTag;
    private int waitingValue;


    /**
     * Allocate a new Rendezvous.
     */
    public Rendezvous () {
        //initialize lock and condition
        this.lock = new Lock(); 
        this.condition = new Condition(lock);
        // nothing waiting at first
        this.isWaiting = false;
    }

    /**
     * Synchronously exchange a value with another thread.  The first
     * thread A (with value X) to exhange will block waiting for
     * another thread B (with value Y).  When thread B arrives, it
     * will unblock A and the threads will exchange values: value Y
     * will be returned to thread A, and value X will be returned to
     * thread B.
     *
     * Different integer tags are used as different, parallel
     * synchronization points (i.e., threads synchronizing at
     * different tags do not interact with each other).  The same tag
     * can also be used repeatedly for multiple exchanges.
     *
     * @param tag the synchronization tag.
     * @param value the integer to exchange.
     */
    public int exchange (int tag, int value) {
	    lock.acquire();

        if (isWaiting && waitingTag == tag) {
            // another thread is waiting with the same tag
            // get the value and set is no longer waiting
            int otherValue = waitingValue;
            waitingValue = value;
            isWaiting = false;

            // wake up the other thread
            condition.wake();
            lock.release();
            // return the otherValue
            return otherValue;
        } else {
            // no thread is waiting so we store the state of the current thread
            isWaiting = true;
            waitingTag = tag;
            waitingValue = value;

            // wait for other thread to arrive
            condition.sleep();

            // after waking up we are no longer waiting
            int otherValue = waitingValue;

            lock.release();
            return otherValue;
        }
    }
}
