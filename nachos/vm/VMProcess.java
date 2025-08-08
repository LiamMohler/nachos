package nachos.vm;
import java.util.Arrays;
import nachos.machine.*;
import nachos.threads.*;
import nachos.userprog.*;
import nachos.vm.*;

/**
 * A <tt>UserProcess</tt> that supports demand-paging.
 */
public class VMProcess extends UserProcess {
	/**
	 * Allocate a new process.
	 */
	public VMProcess() {
		super();
	}

	/**
	 * Save the state of this process in preparation for a context switch.
	 * Called by <tt>UThread.saveState()</tt>.
	 */
	public void saveState() {
		super.saveState();
	}

	/**
	 * Restore the state of this process after a context switch. Called by
	 * <tt>UThread.restoreState()</tt>.
	 */
	public void restoreState() {
		super.restoreState();
	}

	/**
	 * Initializes page tables for this process so that the executable can be
	 * demand-paged.
	 * 
	 * @return <tt>true</tt> if successful.
	 */
	protected boolean loadSections() {
		//return super.loadSections();
		pageTable = new TranslationEntry[numPages];
		for (int i = 0; i < numPages; i++) {
			pageTable[i] = new TranslationEntry(i, -1, false, false, false, false);
		}
		// initialize swapSlots to -1 (notswapped)
		swapSlots = new int[numPages];
		Arrays.fill(swapSlots, -1);
		return true;
	}

	/**
	 * Release any resources allocated by <tt>loadSections()</tt>.
	 */
	protected void unloadSections() {
		for (int i = 0; i < pageTable.length; i++) {
			TranslationEntry entry = pageTable[i];
            // if the entry is valid and has a physical page number, free it
			if (entry.valid && entry.ppn >= 0) {
				UserKernel.freePage(entry.ppn);
				entry.valid = false;
				entry.ppn = -1;
			}
			// free swap slot if this page has one
			if (swapSlots != null && swapSlots.length > i && swapSlots[i] != -1) {
				// return the swap slot to the free list
				VMKernel.freeSwapSlots.add(swapSlots[i]);
				swapSlots[i] = -1;
			}
		}
		super.unloadSections();
	}



	private void handlePageFault(int vaddr) {
		VMKernel.iptLock.acquire();
        int vpn = vaddr / pageSize;
        // bounds checking
        if (vpn < 0 || vpn >= pageTable.length) {
            VMKernel.iptLock.release();
            return;
        }

        TranslationEntry entry = pageTable[vpn];

        // if this page was swapped out, read from swap file
        // check if this page has a swap slot, and if so, read from swap

		if (swapSlots[vpn] != -1) {
            // if swap slot is not -1, then we have swapped this page out, so we want to get that slot
            int swapSlot = swapSlots[vpn];
            byte[] memory = Machine.processor().getMemory();
            int ppn = allocatePhysicalPage(vpn);
            int paddr = ppn * pageSize; 

            //lock to pin already held
            VMKernel.invertedPageTable[ppn].pinned = true;
            //release here so can read
            VMKernel.iptLock.release();
            
            // read from swap
            VMKernel.swapFile.read(swapSlot * pageSize, memory, paddr, pageSize);
            
            //VMKernel.freeSwapSlots.add(swapSlot);
            //swapSlots[vpn] = -1;
            
            // lock to unpin need to acquire 
            VMKernel.iptLock.acquire();
            VMKernel.invertedPageTable[ppn].pinned = false;
            VMKernel.pinCondition.wake();
            
            
            entry.ppn = paddr / pageSize;
            entry.valid = true;
            entry.used = false;
            entry.dirty = false;
            VMKernel.invertedPageTable[entry.ppn] = new VMKernel.IPTEntry(this, vpn);
            VMKernel.iptLock.release();
            return;
        }


        // else we have not swapped this page out so we need to allocate
        int ppn = allocatePhysicalPage(vpn);
        //int paddr = ppn * pageSize;

        // check if this page is in a COFF section
        boolean loadedFromCOFF = false;
        for (int s = 0; s < coff.getNumSections(); s++) {
            CoffSection section = coff.getSection(s);
            int firstVPN = section.getFirstVPN();
            if (vpn >= firstVPN && vpn < firstVPN + section.getLength()) {
                byte[] memory = Machine.processor().getMemory();
                Arrays.fill(memory, ppn * pageSize, (ppn + 1) * pageSize, (byte) 0);
                if (!section.getName().equals(".bss")) {
                    //VMKernel.iptLock.acquire();
                    VMKernel.invertedPageTable[ppn].pinned = true;
                    VMKernel.iptLock.release();

                    section.loadPage(vpn - firstVPN, ppn);

                    VMKernel.iptLock.acquire();
                    VMKernel.invertedPageTable[ppn].pinned = false;
                    VMKernel.pinCondition.wake();
                    //VMKernel.iptLock.release();
                }
                loadedFromCOFF = true;
                break;
            }
        }
		if (!loadedFromCOFF) {
            byte[] memory = Machine.processor().getMemory();
            Arrays.fill(memory, ppn * pageSize, (ppn + 1) * pageSize, (byte) 0);
        }

        entry.ppn = ppn;
        entry.valid = true;
        entry.used = false;
        entry.dirty = false;
        VMKernel.invertedPageTable[ppn] = new VMKernel.IPTEntry(this, vpn);
        VMKernel.iptLock.release();
	}


	/**
	 * Handle a user exception. Called by <tt>UserKernel.exceptionHandler()</tt>
	 * . The <i>cause</i> argument identifies which exception occurred; see the
	 * <tt>Processor.exceptionZZZ</tt> constants.
	 * 
	 * @param cause the user exception that occurred.
	 */
	public void handleException(int cause) {
		Processor processor = Machine.processor();

		switch (cause) {
			// case that we get page fault
			case Processor.exceptionPageFault:
				int vaddr = processor.readRegister(Processor.regBadVAddr);
				//helper function to handle page fault
				handlePageFault(vaddr);
				break;
			default:
				super.handleException(cause);
				break;
		}
	}


	private int allocatePhysicalPage(int vpn) {
        int ppn = UserKernel.allocatePage();
        if (ppn != -1) {
            VMKernel.invertedPageTable[ppn] = new VMKernel.IPTEntry(this, vpn);
            return ppn;
        }

        int numPhysPages = Machine.processor().getNumPhysPages();
        int scanned = 0; // num pages scanned so far
        boolean foundUnpinned = false; // flag to tell if all pages are pinned
        while (true) {
            int hand = VMKernel.clockHand;
            VMKernel.IPTEntry iptEntry = VMKernel.invertedPageTable[hand];
            if (iptEntry != null && !iptEntry.pinned) {
                // the victim of eviction
                TranslationEntry victimEntry = iptEntry.process.pageTable[iptEntry.vpn];
                foundUnpinned = true; // means we found an unpinned page and thus we dont need to sleep
                if (!victimEntry.used) {
                    // if not used, we can evict immediately

                    // only write to swap if dirty or never swapped before
                    if (victimEntry.dirty || iptEntry.process.swapSlots[iptEntry.vpn] == -1) {
                        int swapSlot;
                        // if alrdy has a swap slot
                        if (iptEntry.process.swapSlots[iptEntry.vpn] != -1) {
                            swapSlot = iptEntry.process.swapSlots[iptEntry.vpn];
                        } 
                        // if no swap slot yet but there is a free swap slot
                        else if (!VMKernel.freeSwapSlots.isEmpty()) {
                            swapSlot = VMKernel.freeSwapSlots.removeFirst();
                        }
                        // otherwise make a new swap slot 
                        else {
                            swapSlot = VMKernel.swapPageCounter++;
                        }
                        byte[] memory = Machine.processor().getMemory();
                        int vaddr = hand * pageSize;
                        VMKernel.swapFile.write(swapSlot * pageSize, memory, vaddr, pageSize);
                        iptEntry.process.swapSlots[iptEntry.vpn] = swapSlot;
                    }
                    // always evict the page
                    victimEntry.valid = false;
                    victimEntry.ppn = -1;
                    VMKernel.invertedPageTable[hand] = new VMKernel.IPTEntry(this, vpn);
                    VMKernel.clockHand = (hand + 1) % numPhysPages;
                    return hand;
                } else {
                    // if used, reset the used bit and continue scanning
                    victimEntry.used = false;
                }
            }

            // increment clock hand and scanned amount
            VMKernel.clockHand = (hand + 1) % numPhysPages;
            scanned++;
            if (scanned >= numPhysPages) {
                if (!foundUnpinned) {
                    // all pages are pinned, wait for one to be unpinned (didnt find an unpinned page)
                    VMKernel.pinCondition.sleep();
                    scanned = 0; // start over after waking up
                    foundUnpinned = false; // just making sure flag is false
                } else {
                    // we scanned but found an unpinned so we can keep scanning and wont infinite loop (dont need to sleep)
                    scanned = 0;
                    foundUnpinned = false;
                }
            }
        }
    }

	@Override
    public int readVirtualMemory(int vaddr, byte[] data, int offset, int length) {
        //VMKernel.iptLock.acquire();
        if (offset < 0 || length < 0 || offset + length > data.length) {
            //VMKernel.iptLock.release();
            return 0;
        }

        int transferred = 0;
        while (length > 0) {
            int vpn = vaddr / pageSize;
            int pageOffset = vaddr % pageSize;

            if (vpn < 0 || vpn >= pageTable.length)
                break;

            TranslationEntry entry = pageTable[vpn];
            // make sure page is valid
            if (!entry.valid) {
                handlePageFault(vaddr);
                entry = pageTable[vpn];
                if (!entry.valid)
                    break;
            }

            int ppn = entry.ppn;
            if (ppn < 0 || ppn >= Machine.processor().getNumPhysPages())
                break;

            int paddr = ppn * pageSize + pageOffset;
            int amount = Math.min(length, pageSize - pageOffset);
            amount = Math.min(amount, data.length - offset);
            //safety check ensure not read too much
            amount = Math.min(amount, numPages * pageSize - vaddr);
            if (amount <= 0)
                break;
            // lock ot pin
            VMKernel.iptLock.acquire();
            VMKernel.invertedPageTable[ppn].pinned = true;
            VMKernel.iptLock.release();

            System.arraycopy(Machine.processor().getMemory(), paddr, data, offset, amount);
            entry.used = true;
            
            // lock to unpin
            VMKernel.iptLock.acquire();
            VMKernel.invertedPageTable[ppn].pinned = false;
            VMKernel.pinCondition.wake();
            VMKernel.iptLock.release();

            vaddr += amount;
            offset += amount;
            length -= amount;
            transferred += amount;
        }
        //VMKernel.iptLock.release();
        return transferred;
    }

    @Override
    public int writeVirtualMemory(int vaddr, byte[] data, int offset, int length) {
        //VMKernel.iptLock.acquire();
        if (offset < 0 || length < 0 || offset + length > data.length) {
            //VMKernel.iptLock.release();
            return 0;
        }

        int transferred = 0;
        while (length > 0) {
            int vpn = vaddr / pageSize;
            int pageOffset = vaddr % pageSize;

            if (vpn < 0 || vpn >= pageTable.length)
                break;

            TranslationEntry entry = pageTable[vpn];
            // if not valid page then we fault
            if (!entry.valid) {
                handlePageFault(vaddr);
                entry = pageTable[vpn];
                if (!entry.valid)
                    break;
            }
            // if page is read only then break bc cannot write
            if (entry.readOnly)
                break;

            int ppn = entry.ppn;
            if (ppn < 0 || ppn >= Machine.processor().getNumPhysPages())
                break;

            int paddr = ppn * pageSize + pageOffset;
            int amount = Math.min(length, pageSize - pageOffset);
            amount = Math.min(amount, data.length - offset);
            // make sure we dont write past the end of addr space
            amount = Math.min(amount, numPages * pageSize - vaddr);

            if (amount <= 0)
                break;
            // acquire lock to pin the page
            VMKernel.iptLock.acquire();
            VMKernel.invertedPageTable[ppn].pinned = true;
            VMKernel.iptLock.release();

            // copy data
            System.arraycopy(data, offset, Machine.processor().getMemory(), paddr, amount);
            entry.dirty = true;
            entry.used = true;

            // acquire lock to unpin the page
            VMKernel.iptLock.acquire();
            VMKernel.invertedPageTable[ppn].pinned = false;
            VMKernel.pinCondition.wake();
            VMKernel.iptLock.release();

            vaddr += amount;
            offset += amount;
            length -= amount;
            transferred += amount;
        }
        //VMKernel.iptLock.release();
        return transferred;
    }

    // used to keep track of swap slots
	private int[] swapSlots;

	private static final int pageSize = Processor.pageSize;

	private static final char dbgProcess = 'a';

	private static final char dbgVM = 'v';
}
