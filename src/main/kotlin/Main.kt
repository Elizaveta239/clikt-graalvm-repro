import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands

class Root : CliktCommand(name = "repro") {
    override fun run() = Unit
}

class Allocate : CliktCommand(name = "allocate") {
    override fun run() {
        echo("Allocating...")
        var sink: List<ByteArray> = emptyList()
        repeat(2000) {
            sink = sink + ByteArray(64 * 1024)
            if (sink.size > 100) sink = sink.takeLast(100)
        }
        echo("Allocated, sink size = ${sink.size}")
    }
}

fun main(args: Array<String>) {
    val root = Root().subcommands(Allocate())
    runCli(root, args)  // implementation in src/main4 or src/main5 depending on clikt version
}
