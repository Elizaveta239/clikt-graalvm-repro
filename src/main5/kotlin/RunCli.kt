// clikt 5.x: main() is a top-level extension function in com.github.ajalt.clikt.core.
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.main

fun runCli(cmd: CliktCommand, args: Array<String>) = cmd.main(args)
