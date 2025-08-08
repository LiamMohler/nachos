package nachos.vm;

import nachos.machine.*;
import nachos.threads.*;
import nachos.userprog.*;
import nachos.vm.*;
import java.util.LinkedList;
/**
 * A kernel that can support multiple demand-paging user processes.
 */
public class VMKernel extends UserKernel {
	
	
	public static class IPTEntry {
        public VMProcess process;
        public int vpn;
        public boolean pinned = false;
        public IPTEntry(VMProcess p, int v){
			process = p; 
			vpn = v; 
		}
    }
	// maps vpn to ppn per process
    public static IPTEntry[] invertedPageTable;
    public static OpenFile swapFile;
	// counter for num pages swapped
    public static int swapPageCounter = 0;
	// list of free slots in the swp file
    public static LinkedList<Integer> freeSwapSlots = new LinkedList<>();
    public static int clockHand = 0;
	// lock for the inverted page table
    public static Lock iptLock;
	// condition variable for pinning pages
	public static Condition2 pinCondition;

	/**
	 * Allocate a new VM kernel.
	 */
	public VMKernel() {
		super();
	}

	/**
	 * Initialize this kernel.
	 */
	public void initialize(String[] args) {
		// initialize the user kernel
		super.initialize(args);

		// initialize the inverted page table and swap file
		int numPhysPages = Machine.processor().getNumPhysPages();
        invertedPageTable = new IPTEntry[numPhysPages];
        swapFile = ThreadedKernel.fileSystem.open("swap", true);
        swapPageCounter = 0;
        freeSwapSlots.clear();
		// initialize clock for alg and lock/pin management
        clockHand = 0;
		iptLock = new Lock();
		pinCondition = new Condition2(iptLock);
	}

	/**
	 * Test this kernel.
	 */
	public void selfTest() {
		super.selfTest();
	}

	/**
	 * Start running user programs.
	 */
	public void run() {
		super.run();
	}

	/**
	 * Terminate this kernel. Never returns.
	 */
	public void terminate() {
		super.terminate();
	}

	// dummy variables to make javac smarter
	private static VMProcess dummy1 = null;

	private static final char dbgVM = 'v';
}
