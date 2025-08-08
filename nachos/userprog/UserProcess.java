package nachos.userprog;

import nachos.machine.*;
import nachos.threads.*;
import nachos.userprog.*;
import nachos.vm.*;
import java.util.ArrayList;
import java.util.List;
import java.io.EOFException;

/**
 * Encapsulates the state of a user process that is not contained in its user
 * thread (or threads). This includes its address translation state, a file
 * table, and information about the program being executed.
 * 
 * <p>
 * This class is extended by other classes to support additional functionality
 * (such as additional syscalls).
 * 
 * @see nachos.vm.VMProcess
 * @see nachos.network.NetProcess
 */
public class UserProcess {
	/**
	 * Allocate a new process.
	 */
	public UserProcess() {
		//keep track of the process count
		processCountLock.acquire();
		try {
			UserKernel.processes.add(this);
			processCount++;
		} finally {
			processCountLock.release();
		}

		// make each process have a unique id, NOTE: pid 0 = ROOT
		fileTable = new OpenFile[MAX_OPEN_FILES];
		fileTable[0] = UserKernel.console.openForReading();
		fileTable[1] = UserKernel.console.openForWriting();
		processID = nextProcessID++;
		int numPhysPages = Machine.processor().getNumPhysPages();
		pageTable = new TranslationEntry[numPhysPages];
		for (int i = 0; i < numPhysPages; i++)
			pageTable[i] = new TranslationEntry(i, i, true, false, false, false);
	}

	/**
	 * Allocate and return a new process of the correct class. The class name is
	 * specified by the <tt>nachos.conf</tt> key
	 * <tt>Kernel.processClassName</tt>.
	 * 
	 * @return a new process of the correct class.
	 */
	public static UserProcess newUserProcess() {
		String name = Machine.getProcessClassName ();

		// If Lib.constructObject is used, it quickly runs out
		// of file descriptors and throws an exception in
		// createClassLoader.  Hack around it by hard-coding
		// creating new processes of the appropriate type.

		if (name.equals ("nachos.userprog.UserProcess")) {
		    return new UserProcess ();
		} else if (name.equals ("nachos.vm.VMProcess")) {
		    return new VMProcess ();
		} else {
		    return (UserProcess) Lib.constructObject(Machine.getProcessClassName());
		}
	}

	/**
	 * Execute the specified program with the specified arguments. Attempts to
	 * load the program, and then forks a thread to run it.
	 * 
	 * @param name the name of the file containing the executable.
	 * @param args the arguments to pass to the executable.
	 * @return <tt>true</tt> if the program was successfully executed.
	 */
	public boolean execute(String name, String[] args) {
		if (!load(name, args))
			return false;

		thread = new UThread(this);
		thread.setName(name).fork();

		return true;
	}

	/**
	 * Save the state of this process in preparation for a context switch.
	 * Called by <tt>UThread.saveState()</tt>.
	 */
	public void saveState() {
	}

	/**
	 * Restore the state of this process after a context switch. Called by
	 * <tt>UThread.restoreState()</tt>.
	 */
	public void restoreState() {
		Machine.processor().setPageTable(pageTable);
	}

	/**
	 * Read a null-terminated string from this process's virtual memory. Read at
	 * most <tt>maxLength + 1</tt> bytes from the specified address, search for
	 * the null terminator, and convert it to a <tt>java.lang.String</tt>,
	 * without including the null terminator. If no null terminator is found,
	 * returns <tt>null</tt>.
	 * 
	 * @param vaddr the starting virtual address of the null-terminated string.
	 * @param maxLength the maximum number of characters in the string, not
	 * including the null terminator.
	 * @return the string read, or <tt>null</tt> if no null terminator was
	 * found.
	 */
	public String readVirtualMemoryString(int vaddr, int maxLength) {
		Lib.assertTrue(maxLength >= 0);

		byte[] bytes = new byte[maxLength + 1];

		int bytesRead = readVirtualMemory(vaddr, bytes);

		for (int length = 0; length < bytesRead; length++) {
			if (bytes[length] == 0)
				return new String(bytes, 0, length);
		}

		return null;
	}

	/**
	 * Transfer data from this process's virtual memory to all of the specified
	 * array. Same as <tt>readVirtualMemory(vaddr, data, 0, data.length)</tt>.
	 * 
	 * @param vaddr the first byte of virtual memory to read.
	 * @param data the array where the data will be stored.
	 * @return the number of bytes successfully transferred.
	 */
	public int readVirtualMemory(int vaddr, byte[] data) {
		return readVirtualMemory(vaddr, data, 0, data.length);
	}

	/**
	 * Transfer data from this process's virtual memory to the specified array.
	 * This method handles address translation details. This method must
	 * <i>not</i> destroy the current process if an error occurs, but instead
	 * should return the number of bytes successfully copied (or zero if no data
	 * could be copied).
	 * 
	 * @param vaddr the first byte of virtual memory to read.
	 * @param data the array where the data will be stored.
	 * @param offset the first byte to write in the array.
	 * @param length the number of bytes to transfer from virtual memory to the
	 * array.
	 * @return the number of bytes successfully transferred.
	 */
	public int readVirtualMemory(int vaddr, byte[] data, int offset, int length) {
		Lib.assertTrue(offset >= 0 && length >= 0
				&& offset + length <= data.length);

		byte[] memory = Machine.processor().getMemory();

		if(vaddr <= 0)
			return 0;

		int bytesTransferred = 0;

		while (length > 0) {
			int vpn = vaddr / pageSize;
			int pageOffset = vaddr % pageSize;

			if (vpn < 0 || vpn >= pageTable.length || !pageTable[vpn].valid) {
				break; // Invalid virtual address
        	}

			int ppn = pageTable[vpn].ppn;
			int paddr = ppn * pageSize + pageOffset;

			int amount = Math.min(length, pageSize - pageOffset);
			System.arraycopy(memory, paddr, data, offset, amount);

			vaddr += amount;
			offset += amount;
			length -= amount;
			bytesTransferred += amount;
    	}

		return bytesTransferred;

		// for now, just assume that virtual addresses equal physical addresses
		//if (vaddr < 0 || vaddr >= memory.length)
		//	return 0;

		//int amount = Math.min(length, memory.length - vaddr);
		//System.arraycopy(memory, vaddr, data, offset, amount);

		//return amount;
	}

	/**
	 * Transfer all data from the specified array to this process's virtual
	 * memory. Same as <tt>writeVirtualMemory(vaddr, data, 0, data.length)</tt>.
	 * 
	 * @param vaddr the first byte of virtual memory to write.
	 * @param data the array containing the data to transfer.
	 * @return the number of bytes successfully transferred.
	 */
	public int writeVirtualMemory(int vaddr, byte[] data) {
		return writeVirtualMemory(vaddr, data, 0, data.length);
	}

	/**
	 * Transfer data from the specified array to this process's virtual memory.
	 * This method handles address translation details. This method must
	 * <i>not</i> destroy the current process if an error occurs, but instead
	 * should return the number of bytes successfully copied (or zero if no data
	 * could be copied).
	 * 
	 * @param vaddr the first byte of virtual memory to write.
	 * @param data the array containing the data to transfer.
	 * @param offset the first byte to transfer from the array.
	 * @param length the number of bytes to transfer from the array to virtual
	 * memory.
	 * @return the number of bytes successfully transferred.
	 */
	public int writeVirtualMemory(int vaddr, byte[] data, int offset, int length) {
		Lib.assertTrue(offset >= 0 && length >= 0
				&& offset + length <= data.length);

		byte[] memory = Machine.processor().getMemory();

		if(vaddr <= 0)
			return 0;

		int bytesTransferred = 0;

		while (length > 0) {
			int vpn = vaddr / pageSize;
			int pageOffset = vaddr % pageSize;

			if (vpn < 0 || vpn >= pageTable.length || !pageTable[vpn].valid || pageTable[vpn].readOnly) {
				break; // Invalid virtual address or read-only page
			}

			int ppn = pageTable[vpn].ppn;
			int paddr = ppn * pageSize + pageOffset;

			int amount = Math.min(length, pageSize - pageOffset);
			System.arraycopy(data, offset, memory, paddr, amount);

			vaddr += amount;
			offset += amount;
			length -= amount;
			bytesTransferred += amount;
		}

		return bytesTransferred;
		
		
		
		
		// for now, just assume that virtual addresses equal physical addresses
		/*if (vaddr < 0 || vaddr >= memory.length)
			return 0;

		int amount = Math.min(length, memory.length - vaddr);
		System.arraycopy(data, offset, memory, vaddr, amount);

		return amount;
		*/
	}

	/**
	 * Load the executable with the specified name into this process, and
	 * prepare to pass it the specified arguments. Opens the executable, reads
	 * its header information, and copies sections and arguments into this
	 * process's virtual memory.
	 * 
	 * @param name the name of the file containing the executable.
	 * @param args the arguments to pass to the executable.
	 * @return <tt>true</tt> if the executable was successfully loaded.
	 */
	private boolean load(String name, String[] args) {
		Lib.debug(dbgProcess, "UserProcess.load(\"" + name + "\")");

		OpenFile executable = ThreadedKernel.fileSystem.open(name, false);
		if (executable == null) {
			Lib.debug(dbgProcess, "\topen failed");
			return false;
		}

		try {
			coff = new Coff(executable);
		}
		catch (EOFException e) {
			executable.close();
			Lib.debug(dbgProcess, "\tcoff load failed");
			return false;
		}

		// make sure the sections are contiguous and start at page 0
		numPages = 0;
		for (int s = 0; s < coff.getNumSections(); s++) {
			CoffSection section = coff.getSection(s);
			if (section.getFirstVPN() != numPages) {
				coff.close();
				Lib.debug(dbgProcess, "\tfragmented executable");
				return false;
			}
			numPages += section.getLength();
		}

		// make sure the argv array will fit in one page
		byte[][] argv = new byte[args.length][];
		int argsSize = 0;
		for (int i = 0; i < args.length; i++) {
			argv[i] = args[i].getBytes();
			// 4 bytes for argv[] pointer; then string plus one for null byte
			argsSize += 4 + argv[i].length + 1;
		}
		if (argsSize > pageSize) {
			coff.close();
			Lib.debug(dbgProcess, "\targuments too long");
			return false;
		}

		// program counter initially points at the program entry point
		initialPC = coff.getEntryPoint();

		// next comes the stack; stack pointer initially points to top of it
		numPages += stackPages;
		initialSP = numPages * pageSize;

		// and finally reserve 1 page for arguments
		numPages++;

		Lib.debug(dbgProcess, "UserProcess.load: " + numPages + " pages in address space (" + Machine.processor().getNumPhysPages() + " physical pages)");

		/*
		 * Layout of the Nachos user process address space.
		 * The code above calculates the total number of pages
		 * in the address space for this executable.
		 *
		 * +------------------+
		 * | Code and data    |
		 * | pages from       |   size = num pages in COFF file
		 * | executable file  |
		 * | (COFF file)      |
		 * +------------------+
		 * | Stack pages      |   size = stackPages
		 * +------------------+
		 * | Arg page         |   size = 1
		 * +------------------+
		 *
		 * Page 0 is at the top, and the last page at the
		 * bottom is the arg page at numPages-1.
		 */

		if (!loadSections())
			return false;

		// store arguments in last page
		int entryOffset = (numPages - 1) * pageSize;
		int stringOffset = entryOffset + args.length * 4;

		this.argc = args.length;
		this.argv = entryOffset;

		for (int i = 0; i < argv.length; i++) {
			byte[] stringOffsetBytes = Lib.bytesFromInt(stringOffset);
			Lib.assertTrue(writeVirtualMemory(entryOffset, stringOffsetBytes) == 4);
			entryOffset += 4;
			Lib.assertTrue(writeVirtualMemory(stringOffset, argv[i]) == argv[i].length);
			stringOffset += argv[i].length;
			Lib.assertTrue(writeVirtualMemory(stringOffset, new byte[] { 0 }) == 1);
			stringOffset += 1;
		}

		return true;
	}

	/**
	 * Allocates memory for this process, and loads the COFF sections into
	 * memory. If this returns successfully, the process will definitely be run
	 * (this is the last step in process initialization that can fail).
	 * 
	 * @return <tt>true</tt> if the sections were successfully loaded.
	 */
	protected boolean loadSections() {
		if (numPages > Machine.processor().getNumPhysPages()) {
			coff.close();
			Lib.debug(dbgProcess, "\tinsufficient physical memory");
			return false;
		}

		// need to allocate a page table for the process
		pageTable = new TranslationEntry[numPages];

		// allocate the number of pages neededd for the process
		for (int i = 0; i < numPages; i++) {
			int ppn = UserKernel.allocatePage();
			if (ppn == -1) {
				unloadSections(); // free allocated pages that are half loaded
				return false;
			}
			pageTable[i] = new TranslationEntry(i, ppn, true, false, false, false);
    	}


		// load sections, need to change this to use the physical page number
		for (int s = 0; s < coff.getNumSections(); s++) {
			CoffSection section = coff.getSection(s);

			Lib.debug(dbgProcess, "\tinitializing " + section.getName()
					+ " section (" + section.getLength() + " pages)");

			for (int i = 0; i < section.getLength(); i++) {
				int vpn = section.getFirstVPN() + i;
				TranslationEntry entry = pageTable[vpn];
				entry.readOnly = section.isReadOnly();
				// for now, just assume virtual addresses=physical addresses
				// section.loadPage(i, vpn);

				//  physical address now different
				section.loadPage(i, entry.ppn);
			}
		}

		return true;
	}

	/**
	 * Release any resources allocated by <tt>loadSections()</tt>.
	 */
	protected void unloadSections() {
		// loop through page table
		for (int i = 0; i < pageTable.length; i++) {
			//if its a valid page we wanna free it
			if (pageTable[i].valid) {
				// free the page andf set valid to false
				UserKernel.freePage(pageTable[i].ppn);
				pageTable[i].valid = false;
			}
    	}
	}

	/**
	 * Initialize the processor's registers in preparation for running the
	 * program loaded into this process. Set the PC register to point at the
	 * start function, set the stack pointer register to point at the top of the
	 * stack, set the A0 and A1 registers to argc and argv, respectively, and
	 * initialize all other registers to 0.
	 */
	public void initRegisters() {
		Processor processor = Machine.processor();

		// by default, everything's 0
		for (int i = 0; i < processor.numUserRegisters; i++)
			processor.writeRegister(i, 0);

		// initialize PC and SP according
		processor.writeRegister(Processor.regPC, initialPC);
		processor.writeRegister(Processor.regSP, initialSP);

		// initialize the first two argument registers to argc and argv
		processor.writeRegister(Processor.regA0, argc);
		processor.writeRegister(Processor.regA1, argv);
	}

	/**
	 * Handle the halt() system call.
	 */
	private int handleHalt() {
		Lib.debug(dbgProcess, "UserProcess.handleHalt");

		// only the root process can halt the machine

		if (processID != 0) {
       		return -1; 
    	}

		Machine.halt();

		Lib.assertNotReached("Machine.halt() did not halt machine!");
		return 0;
	}

	/**
	 * Handle the exit() system call.
	 */
	private int handleExit(int status) {
	        // Do not remove this call to the autoGrader...
		Machine.autoGrader().finishingCurrentProcess(status);
		// ...and leave it as the top of handleExit so that we
		// can grade your implementation.

		// for now, simply print out the value of the exit
		// status for debugging, and unconditionally terminate
		// with just one process
		//System.out.println ("UserProcess.handleExit (" + status + ")");
		//Kernel.kernel.terminate();

		exitStatus = status;
		normalExit = true;

		processCountLock.acquire();
		try {
			processCount--;
			UserKernel.processes.remove(this);
		} finally {
			processCountLock.release();
		}

		// close all open files in the processes file table
		for (int i = 0; i < MAX_OPEN_FILES; i++) {
			if (fileTable[i] != null) {
				fileTable[i].close();
				fileTable[i] = null;
			}
		}
		// unload the sections of the process to free memory
		unloadSections();

		//might need a lock
		for (UserProcess child : children) {
        	child.parent = null;
		}
		children.clear();

		// Set exit status and notify the parent

		// might need to change up lock stuff
		// not when processID is 0 but when there are 0 processes left
		//processCountLock.acquire();
		if (getProcessCount() == 0) {
			Kernel.kernel.terminate();
		} else {
			UThread.finish();
		}
		//processCountLock.release();

		return 0;
	}
	public static int getProcessCount() {
		processCountLock.acquire();
		try {
			return processCount;
		} finally {
			processCountLock.release();
		}
	}


	/**
	 * Handle the exex() system call.
	 */
	private int handleExec(int namePtr, int argc, int argv) {
		// read from virtual memory name of string
		String name = readVirtualMemoryString(namePtr, MAX_STRING_LENGTH);
		if (name == null || argc < 0) {
			return -1; // Invalid arguments
		}

		// read arguments from virtual memory
		String[] args = new String[argc];
		for (int i = 0; i < argc; i++) {
			byte[] argPtrBytes = new byte[4];
			if (readVirtualMemory(argv + i * 4, argPtrBytes) != 4) {
				return -1; // invalid pointer
			}
			int argPtr = Lib.bytesToInt(argPtrBytes, 0);
			args[i] = readVirtualMemoryString(argPtr, MAX_STRING_LENGTH);
			if (args[i] == null) {
				return -1; // invalid str
			}
		}

		// create and execute the child process
		UserProcess child = UserProcess.newUserProcess();
		if (!child.execute(name, args)) {
			return -1; // Failed to execute the program
		}

		// set child's parent to cur process
		child.parent = this;
		children.add(child);

		return child.processID;
	}

	/**
	 * Handle the join() system call.
	 */
	private int handleJoin(int processID, int statusPtr) {
		UserProcess child = null;

		// find the child process with the given process ID
		for (UserProcess c : children) {
			if (c.processID == processID) {
				child = c;
				break;
			}
		}
		if (child == null) {
			return -1; // not a child process
		}

		child.thread.join();

		children.remove(child);

		if(child.abnormExit == true){
			return 0;
		}

		if (statusPtr > 0) {
			if (child.exitStatus == null) {
				return -1; // NOT CORRECT EXIT from chikd
			}
			byte[] statusBytes = Lib.bytesFromInt(child.exitStatus);
			// check if 4 bytes were written, if not then error (int is 4 bytes)
			if (writeVirtualMemory(statusPtr, statusBytes) != 4) {
				return -1; // failed to write the status to virtual memory
			}
		}
		
		if(child.normalExit){
			return 1;
		}
		else{
			return 0;
		}
	}

	/**
	 * Handle the creat() system call.
	 */
	private int handleCreat(int namePtr) {
		// this function will read in the data from virtual memory then convert it to a java string
	    String name = readVirtualMemoryString(namePtr, MAX_STRING_LENGTH);
	    if (name == null) 
			// this will happen if the string is invalid or null terminator not found
			return -1;
		
		// args are name and if create is true
		// we want to create the file with the name given
	    OpenFile file = ThreadedKernel.fileSystem.open(name, true);
	    if (file == null) 
			// could not be created/opened
			return -1;

		//truncate done through filesystem -> stubFileSystem

		//find empty slot in table		
	    for (int i = 0; i < MAX_OPEN_FILES; i++) {
	        if (fileTable[i] == null) {
	            fileTable[i] = file;
	            return i; // return the file descriptor (index in the table of the file)
	        }
	    }

	    file.close();
	    return -1; // no available file descriptor
	}

	/**
	 * Handle the open() system call.
	 */
	private int handleOpen(int namePtr) {
		// convert virtual mem to java string
	    String name = readVirtualMemoryString(namePtr, MAX_STRING_LENGTH);
	    if (name == null) 
			return -1;

		// open file in read mode (not create)
	    OpenFile file = ThreadedKernel.fileSystem.open(name, false);
	    if (file == null) 
			return -1;

		// find an empty slot in the file table
	    for (int i = 0; i < MAX_OPEN_FILES; i++) {
	        if (fileTable[i] == null) {
	            fileTable[i] = file;
	            return i; //return file descriptor
	        }
	    }

	    file.close();
	    return -1; // No available file descriptor
	}

	/**
	 * Handle the read() system call.
	 */
	private int handleRead(int fd, int bufferPtr, int size) {
		// need to check if fs is valid location within the table
		// we dont want it to be null or there is nothing there
		// and we dont want the size of the read to be negative
	    if (fd < 0 || fd >= MAX_OPEN_FILES || fileTable[fd] == null || size < 0) 
			return -1; //error

		if(bufferPtr <= 0)
			return -1;

		// get the file from the table
	    OpenFile file = fileTable[fd];
		//make sure file is found
		if(file == null) 
			return -1;

		// read the file into a buffer with size of the page OR the size of the file 
		// if its smaller, but should be the same as the size of the file since it should
		// not be larger than the page size
		
	    byte[] buffer = new byte[Processor.pageSize];
	    int totalBytesRead = 0;


		// read the file in chunks of the buffer size
	    while (size > 0) {
			int bytesToRead = Math.min(size, buffer.length);

	        int bytesRead = file.read(buffer, 0, bytesToRead);
	        if (bytesRead == -1) 
				return -1; // error in reading the file, might need to do something weird here
	        
			if (bytesRead == 0) 
				break; // we reached EOF, so just break out of loop and return what we read

			// write the buffer to the virtual memory
	        int bytesWritten = writeVirtualMemory(bufferPtr, buffer, 0, bytesRead);
	        if (bytesWritten != bytesRead) 
				return -1; // error in writing to virtual memory

			//keep track of the buffer pointer and size and how much read
	        bufferPtr += bytesWritten;
	        size -= bytesWritten;
	        totalBytesRead += bytesWritten;
	    }

		//return total
	    return totalBytesRead;
	}

	/**
	 * Handle the write() system call.
	 */
	private int handleWrite(int fd, int bufferPtr, int size) {

		// this works similar to the read just in reverse
		// we want to read from virtual memory instead of the file,
		// then we want to write to the file instead of the virtual memory
	    if (fd < 0 || fd >= MAX_OPEN_FILES || fileTable[fd] == null || size < 0) 
			return -1;

		//what if valid is 0. might need to be only less than 0
		if(bufferPtr <= 0)
			return -1;
		
	    OpenFile file = fileTable[fd];
	    byte[] buffer = new byte[Processor.pageSize];
	    int totalBytesWritten = 0;

	    while (size > 0) {
	        int bytesToRead = Math.min(size, buffer.length);
	        int bytesRead = readVirtualMemory(bufferPtr, buffer, 0, bytesToRead);
			// is an error if we dont read all needed bytes
			// maybe bytesRead != bytesToRead
	        if (bytesRead != Math.min(size, pageSize)) 
				return -1;

	        int bytesWritten = file.write(buffer, 0, bytesRead);
			// if we dont write all then thats an error code
	        if (bytesWritten != bytesRead) 
				return -1;


			// update vals
	        bufferPtr += bytesWritten;
	        size -= bytesWritten;
	        totalBytesWritten += bytesWritten;
	    }
		//return
	    return totalBytesWritten;
	}

	/**
	 * Handle the close() system call.
	 */
	private int handleClose(int fd) {
	    if (fd < 0 || fd >= MAX_OPEN_FILES || fileTable[fd] == null) return -1;

	    fileTable[fd].close();
	    fileTable[fd] = null;
	    return 0;
	}

	/**
	 * Handle the unlink() system call.
	 */
	private int handleUnlink(int namePtr) {
	    String name = readVirtualMemoryString(namePtr, MAX_STRING_LENGTH);
	    if (name == null) 
			return -1;
		// remove the file from the file system
	    if (ThreadedKernel.fileSystem.remove(name))
			return 0;
		else 
			return -1;
		
	}
	
	// return the table of translation entries for this process
	public TranslationEntry[] getPageTable() {
		return pageTable;
	}
		
	// syscall numbers are here
	// note that creat is called syscallCreate but refers to the same system call
	private static final int syscallHalt = 0, syscallExit = 1, syscallExec = 2,
			syscallJoin = 3, syscallCreate = 4, syscallOpen = 5,
			syscallRead = 6, syscallWrite = 7, syscallClose = 8,
			syscallUnlink = 9;

	/**
	 * Handle a syscall exception. Called by <tt>handleException()</tt>. The
	 * <i>syscall</i> argument identifies which syscall the user executed:
	 * 
	 * <table>
	 * <tr>
	 * <td>syscall#</td>
	 * <td>syscall prototype</td>
	 * </tr>
	 * <tr>
	 * <td>0</td>
	 * <td><tt>void halt();</tt></td>
	 * </tr>
	 * <tr>
	 * <td>1</td>
	 * <td><tt>void exit(int status);</tt></td>
	 * </tr>
	 * <tr>
	 * <td>2</td>
	 * <td><tt>int  exec(char *name, int argc, char **argv);
	 * 								</tt></td>
	 * </tr>
	 * <tr>
	 * <td>3</td>
	 * <td><tt>int  join(int pid, int *status);</tt></td>
	 * </tr>
	 * <tr>
	 * <td>4</td>
	 * <td><tt>int  creat(char *name);</tt></td>
	 * </tr>
	 * <tr>
	 * <td>5</td>
	 * <td><tt>int  open(char *name);</tt></td>
	 * </tr>
	 * <tr>
	 * <td>6</td>
	 * <td><tt>int  read(int fd, char *buffer, int size);
	 * 								</tt></td>
	 * </tr>
	 * <tr>
	 * <td>7</td>
	 * <td><tt>int  write(int fd, char *buffer, int size);
	 * 								</tt></td>
	 * </tr>
	 * <tr>
	 * <td>8</td>
	 * <td><tt>int  close(int fd);</tt></td>
	 * </tr>
	 * <tr>
	 * <td>9</td>
	 * <td><tt>int  unlink(char *name);</tt></td>
	 * </tr>
	 * </table>
	 * 
	 * @param syscall the syscall number.
	 * @param a0 the first syscall argument.
	 * @param a1 the second syscall argument.
	 * @param a2 the third syscall argument.
	 * @param a3 the fourth syscall argument.
	 * @return the value to be returned to the user.
	 */
	public int handleSyscall(int syscall, int a0, int a1, int a2, int a3) {
	    switch (syscall) {
	        case syscallHalt:
	            return handleHalt();
	        
			//TASK 2
			case syscallExit:
	            return handleExit(a0);
			case syscallExec:
	            return handleExec(a0, a1, a2);
			case syscallJoin:
	            return handleJoin(a0, a1);
			
			// add syscall function calls different syscalls TASK 1
	        case syscallCreate:
	            return handleCreat(a0);
	        case syscallOpen:
	            return handleOpen(a0);
	        case syscallRead:
	            return handleRead(a0, a1, a2);
	        case syscallWrite:
	            return handleWrite(a0, a1, a2);
	        case syscallClose:
	            return handleClose(a0);
	        case syscallUnlink:
	            return handleUnlink(a0);
	        
			default:
	            Lib.debug(dbgProcess, "Unknown syscall " + syscall);
	            Lib.assertNotReached("Unknown system call!");
	    }
	    return 0;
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
		case Processor.exceptionSyscall:
			int result = handleSyscall(processor.readRegister(Processor.regV0),
					processor.readRegister(Processor.regA0),
					processor.readRegister(Processor.regA1),
					processor.readRegister(Processor.regA2),
					processor.readRegister(Processor.regA3));
			processor.writeRegister(Processor.regV0, result);
			processor.advancePC();
			break;

		default:
			//Lib.debug(dbgProcess, "Unexpected exception: "
			//		+ Processor.exceptionNames[cause]);
			//Lib.assertNotReached("Unexpected exception");

			// instead of breaking breaking the whole program, just exit the process
			// with -1 status
			Lib.debug(dbgProcess, "Unexpected exception: " + Processor.exceptionNames[cause]);
			abnormExit = true;
            handleExit(0); // terminate process with exception
            break;
		}
	}

	/** The program being run by this process. */
	protected Coff coff;

	/** This process's page table. */
	protected TranslationEntry[] pageTable;

	/** The number of contiguous pages occupied by the program. */
	protected int numPages;

	/** The number of pages in the program's stack. */
	protected final int stackPages = 8;

	/** The thread that executes the user-level program. */
        protected UThread thread;
    
	private int initialPC, initialSP;

	private int argc, argv;

	private static final int pageSize = Processor.pageSize;

	private static final char dbgProcess = 'a';

	// need to add max length and max files open
	// might need to be 257 is the terminating string needs to be included
	// does not need to since the readVirtualMemoryString method handles it by using maxLength + 1
	private static final int MAX_STRING_LENGTH = 256;
	private static final int MAX_OPEN_FILES = 16;
	
	//need to create file table to hold open files
	private OpenFile[] fileTable;


	private static int nextProcessID = 0; // static counter for unique process IDs
	private int processID;               // unique ID for this process
	private UserProcess parent;          // reference to the parent process
	private List<UserProcess> children = new ArrayList<>(); // list of child processes
	private Integer exitStatus = null;   // exit status of the process
	private boolean normalExit = false;  // whether the process exited normally
	private boolean abnormExit = false; // whether the process exited abnormally (kind of redundant but might be edge case)


	// track  num of processes for exit
	private static int processCount = 0;
	private static Lock processCountLock = new Lock();
}
