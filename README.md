# Nachos Project

This repository contains implementations for three major projects in operating systems:

### Project 1: Threads

The baseline Nachos implementation has an incomplete thread system. This project completes it and uses it to solve synchronization problems.

**Key Components:**
- Complete implementation of the Alarm class with `waitUntil()` functionality
- Implement `join()` functionality in KThread
- Implement condition variables using interrupt disable/restore (Condition2)
- Implement `sleepFor()` method with timeout functionality
- Implement the Rendezvous class for thread value exchange
- Future class implementation

**Background:**
Properly synchronized code should work regardless of the order the scheduler chooses to run threads. Code must handle `KThread.yield()` calls at any point where interrupts are enabled.

### Project 2: Multiprogramming

Implements a core set of system calls and supports multiprogramming of user-level programs, enabling user-level programs to invoke Nachos kernel routines.

**Key Components:**
- File system calls: `creat`, `open`, `read`, `write`, `close`, `unlink`
- Memory management for multiple processes
- Process system calls: `exec`, `join`, `exit`
- Bullet-proofing against user program errors
- Named pipes for interprocess communication

**Background:**
Nachos emulates user programs executing on a MIPS R3000 processor, providing complete control over instruction execution, address translation, and interrupt/exception handling.

### Project 3: Demand Paging

Implements sophisticated memory management with demand paging and page replacement, allowing physical pages to be allocated on demand and stored on disk when not fitting in physical memory.

**Key Components:**
- Demand paging using page faults for dynamic page initialization
- Page replacement with clock algorithm
- Lazy loading - processes load no pages when started
- Page pinning for temporary memory protection
- Swap file management for evicted pages
- Optimizations: dirty bit usage and fine-grained locking

**Background:**
Virtual memory allows the kernel to "overbook" memory by executing more processes than would fit in machine memory, using page faults to multiplex available physical page frames among process virtual pages.

## Directory Structure

**Important:** Do not change the directory structure from:

```bash
.
├── README.md
└── nachos
    ├── Makefile
    ├── README
    ├── ag
    ├── bin
    ├── machine
    ├── network
    ├── proj0
    ├── proj1
    ├── proj2
    ├── proj3
    ├── security
    ├── test
    ├── threads
    ├── userprog
    └── vm
```

## Building and Running

To compile and run Nachos:

```bash
cd nachos/proj[1|2|3]
make
nachos [options]
```

For user programs:
```bash
nachos -x program.coff
```

## Credits

Nachos was originally written by Wayne A. Christopher, Steven J. Procter, and Thomas E. Anderson. It incorporates the SPIM simulator written by John Ousterhout. Nachos was rewritten in Java by Daniel Hettena.

This version of Nachos was borrowed from CS162 at Berkeley and modified for use in this course.

## Copyright

Copyright (c) 1992-2001 The Regents of the University of California. All rights reserved.

Permission to use, copy, modify, and distribute this software and its documentation for any purpose, without fee, and without written agreement is hereby granted, provided that the above copyright notice and the following two paragraphs appear in all copies of this software.