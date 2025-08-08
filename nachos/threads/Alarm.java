package nachos.threads;

import nachos.machine.*;
import java.util.PriorityQueue;

/**
 * Uses the hardware timer to provide preemption, and to allow threads to sleep
 * until a certain time.
 */
public class Alarm {
	
	// The waitQueue is a priority queue that stores threads and their wake-up times
	private PriorityQueue<WaitThread> waitQueue = new PriorityQueue<>();

    // Inner class to store thread and wake-up time
    private static class WaitThread implements Comparable<WaitThread> {
        KThread thread;
        long wakeTime;

        WaitThread(KThread thread, long wakeTime) {
            this.thread = thread;
            this.wakeTime = wakeTime;
        }
	
        @Override
        public int compareTo(WaitThread other) {
            return Long.compare(this.wakeTime, other.wakeTime);
        }
    }
	
	
	/**
	 * Allocate a new Alarm. Set the machine's timer interrupt handler to this
	 * alarm's callback.
	 * 
	 * <p>
	 * <b>Note</b>: Nachos will not function correctly with more than one alarm.
	 */
	public Alarm() {
		Machine.timer().setInterruptHandler(new Runnable() {
			public void run() {
				timerInterrupt();
			}
		});
	}

	/**
	 * The timer interrupt handler. This is called by the machine's timer
	 * periodically (approximately every 500 clock ticks). Causes the current
	 * thread to yield, forcing a context switch if there is another thread that
	 * should be run.
	 */
	public void timerInterrupt() {
		// if(top of queue is ready) use priority queue to wake up threads until cant be woken up
		
		boolean intStatus = Machine.interrupt().disable();
		// wake up threads who need to be
		while (!waitQueue.isEmpty() && waitQueue.peek().wakeTime <= Machine.timer().getTime()) {
			WaitThread waitThread = waitQueue.poll(); // Remove the thread from the queue
			waitThread.thread.ready(); // Wake up the thread
		}
		Machine.interrupt().restore(intStatus);
    
		// yield the current thread
		KThread.currentThread().yield(); 
	}

	/**
	 * Put the current thread to sleep for at least <i>x</i> ticks, waking it up
	 * in the timer interrupt handler. The thread must be woken up (placed in
	 * the scheduler ready set) during the first timer interrupt where
	 * 
	 * <p>
	 * <blockquote> (current time) >= (WaitUntil called time)+(x) </blockquote>
	 * 
	 * @param x the minimum number of clock ticks to wait.
	 * 
	 * @see nachos.machine.Timer#getTime()
	 */
	public void waitUntil(long x) {
		// negative or zero time is not valid
		if(x <= 0) {
			return;
		}
		long wakeTime = Machine.timer().getTime() + x; // Calculate the wake-up time
		boolean intStatus = Machine.interrupt().disable(); // Disable interrupts
		waitQueue.add(new WaitThread(KThread.currentThread(), wakeTime));
		KThread.sleep(); // Put the thread to sleep
		Machine.interrupt().restore(intStatus); // Restore interrupts
	}

        /**
	 * Cancel any timer set by <i>thread</i>, effectively waking
	 * up the thread immediately (placing it in the scheduler
	 * ready set) and returning true.  If <i>thread</i> has no
	 * timer set, return false.
	 * 
	 * <p>
	 * @param thread the thread whose timer should be cancelled.
	 */
        public boolean cancel(KThread thread) {
		boolean intStatus = Machine.interrupt().disable();

		// find the thread in waitQueue
		for (WaitThread waitThread : waitQueue) {
			if (waitThread.thread == thread) {
				waitQueue.remove(waitThread); // remove the thread from the queue
				thread.ready(); // wke up the thread
				Machine.interrupt().restore(intStatus);
				return true; // success
			}
		}

		Machine.interrupt().restore(intStatus);
		return false; // fail to find
	}

	public static void alarmTest1() {
	int durations[] = {1000, 10*1000, 100*1000};
	long t0, t1;

	for (int d : durations) {
	    t0 = Machine.timer().getTime();
	    ThreadedKernel.alarm.waitUntil (d);
	    t1 = Machine.timer().getTime();
	    System.out.println ("alarmTest1: waited for " + (t1 - t0) + " ticks");
	}
    }

    // Implement more test methods here ...

    // Invoke Alarm.selfTest() from ThreadedKernel.selfTest()
    public static void selfTest() {
	//alarmTest1();

	// Invoke your other test methods here ...
    }
}
