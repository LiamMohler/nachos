package nachos.threads;

import nachos.machine.*;
import java.util.LinkedList;

/**
 * An implementation of condition variables that disables interrupt()s for
 * synchronization.
 * 
 * <p>
 * You must implement this.
 * 
 * @see nachos.threads.Condition
 */
public class Condition2 {
	//queue<KThread> waitQueue = new LinkedList<KThread>();
	
	/**
	 * Allocate a new condition variable.
	 * 
	 * @param conditionLock the lock associated with this condition variable.
	 * The current thread must hold this lock whenever it uses <tt>sleep()</tt>,
	 * <tt>wake()</tt>, or <tt>wakeAll()</tt>.
	 */
	public Condition2(Lock conditionLock) {
		this.conditionLock = conditionLock;
	}

	/**
	 * Atomically release the associated lock and go to sleep on this condition
	 * variable until another thread wakes it using <tt>wake()</tt>. The current
	 * thread must hold the associated lock. The thread will automatically
	 * reacquire the lock before <tt>sleep()</tt> returns.
	 */
	public void sleep() {
		Lib.assertTrue(conditionLock.isHeldByCurrentThread());

		boolean intStatus = Machine.interrupt().disable();

        // add to wait queue
        waitQueue.add(KThread.currentThread());

        // release the lock and put the thread to sleep
        conditionLock.release();
        KThread.sleep();

        // get lock again when awake
        conditionLock.acquire();
        Machine.interrupt().restore(intStatus);
	}

	/**
	 * Wake up at most one thread sleeping on this condition variable. The
	 * current thread must hold the associated lock.
	 */
	public void wake() {
		// check if the current thread holds the lock
		Lib.assertTrue(conditionLock.isHeldByCurrentThread());

		boolean intStatus = Machine.interrupt().disable();

        // wake up one thread from the wait queue, if any
        if (!waitQueue.isEmpty()) {
            KThread thread = waitQueue.removeFirst();
            thread.ready(); // move the thread to the ready queue
        }

        Machine.interrupt().restore(intStatus);
	}

	/**
	 * Wake up all threads sleeping on this condition variable. The current
	 * thread must hold the associated lock.
	 */
	public void wakeAll() {
		Lib.assertTrue(conditionLock.isHeldByCurrentThread());

		boolean intStatus = Machine.interrupt().disable();

        // wake up all in queue
        while (!waitQueue.isEmpty()) {
            KThread thread = waitQueue.removeFirst();
            thread.ready(); // move to ready queue
        }

        Machine.interrupt().restore(intStatus);
	}

    /**
	 * Atomically release the associated lock and go to sleep on
	 * this condition variable until either (1) another thread
	 * wakes it using <tt>wake()</tt>, or (2) the specified
	 * <i>timeout</i> elapses.  The current thread must hold the
	 * associated lock.  The thread will automatically reacquire
	 * the lock before <tt>sleep()</tt> returns.
	 */
	public void sleepFor(long timeout) {
		Lib.assertTrue(conditionLock.isHeldByCurrentThread());

		boolean intStatus = Machine.interrupt().disable();
		waitQueue.add(KThread.currentThread());

		// release the lock and schedule a timer to wake up the thread
		conditionLock.release();
		ThreadedKernel.alarm.waitUntil(timeout);

		// reacquire the lock after being woken up
		conditionLock.acquire();

		// remove the thread from the wait queue
		waitQueue.remove(KThread.currentThread());

		Machine.interrupt().restore(intStatus);
	}

        private Lock conditionLock;
		private LinkedList<KThread> waitQueue = new LinkedList<>();
}
