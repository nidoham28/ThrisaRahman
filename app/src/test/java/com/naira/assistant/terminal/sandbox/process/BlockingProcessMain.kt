package com.naira.assistant.terminal.sandbox.process

/**
 * Prints one line, then blocks for the given number of milliseconds (default 30 s).
 *
 * Launched as a real child process by the sandbox runner tests, which need a process that is
 * provably alive after it has started. It deliberately uses no Kotlin stdlib call, so the class
 * directory alone is a sufficient classpath for the child JVM.
 */
object BlockingProcessMain {
    @JvmStatic
    fun main(args: Array<String>?) {
        val millis = if (args != null && args.size > 0) java.lang.Long.parseLong(args[0]) else 30_000L
        System.out.println("started")
        System.out.flush()
        Thread.sleep(millis)
    }
}
