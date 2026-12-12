// What an iOS crash report carries for the server to turn the addresses of its stack trace into names, as the Countly
// iOS SDK sends it: the binary images the addresses are in, each with the address it is loaded at and its build UUID,
// and the name, build UUID and architecture of the app's executable.
@file:OptIn(ExperimentalNativeApi::class)

package ly.count.kmp.sdk

import kotlinx.cinterop.COpaque
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toKString
import kotlinx.cinterop.toLong
import platform.darwin.LC_UUID
import platform.darwin.MH_EXECUTE
import platform.darwin.MH_MAGIC_64
import platform.darwin.load_command
import platform.darwin.mach_header_64
import platform.darwin.uuid_command
import platform.posix.Dl_info
import platform.posix.RTLD_MAIN_ONLY
import platform.posix.dladdr
import platform.posix.dlsym
import kotlin.experimental.ExperimentalNativeApi

/**
 * The hexadecimal numbers of a stack trace: the address of each frame and, for a frame without a symbol, the address
 * its image is loaded at.
 */
private val hexadecimalNumber = Regex("0x[0-9a-fA-F]+")

/** The architecture the app is built for, as the iOS SDK names it. */
private val architecture: String = when (Platform.cpuArchitecture) {
    CpuArchitecture.ARM64 -> "arm64"
    CpuArchitecture.X64 -> "x86_64"
    else -> Platform.cpuArchitecture.name.lowercase()
}

/** The app's executable, whose header the dynamic loader finds by its symbol; null when it finds none. */
private val appExecutable: BinaryImage? by lazy {
    dlsym(RTLD_MAIN_ONLY, "_mh_execute_header")?.let { imageAt(it.toLong()) }
}

internal actual fun crashSymbolicationFields(stackTrace: String): Map<String, Any> {
    val addresses = hexadecimalNumber.findAll(stackTrace).mapNotNullTo(LinkedHashSet()) { it.value.substring(2).toULongOrNull(16) }
    val images = LinkedHashMap<String, BinaryImage>()
    for (address in addresses) {
        val image = imageAt(address.toLong()) ?: continue
        images[image.name] = image
    }

    val executable = appExecutable ?: images.values.firstOrNull { it.isExecutable }
    return mapOf(
        "_binary_images" to images.mapValues { (_, image) -> mapOf("la" to image.loadAddressText, "id" to image.buildUuid) },
        "_build_uuid" to (executable?.buildUuid ?: ""),
        "_executable_name" to (executable?.name ?: ""),
        "_architecture" to architecture,
    )
}

/** A binary image of the process: its file's [name], the address it is loaded at, and its [buildUuid]. */
private class BinaryImage(val name: String, private val loadAddress: Long, val buildUuid: String, val isExecutable: Boolean) {
    /** The address the image is loaded at, as the iOS SDK writes it. */
    val loadAddressText: String get() = "0x" + loadAddress.toULong().toString(16).uppercase()
}

/** The image that holds [address]; null when none does, or when the image has no build UUID to find its symbols by. */
private fun imageAt(address: Long): BinaryImage? = memScoped {
    val info = alloc<Dl_info>()
    if (dladdr(address.toCPointer<COpaque>(), info.ptr) == 0) {
        return null
    }

    val header = info.dli_fbase?.reinterpret<mach_header_64>() ?: return null
    val path = info.dli_fname?.toKString() ?: return null
    //the images of a 64-bit process have 64-bit headers
    if (header.pointed.magic != MH_MAGIC_64) {
        return null
    }
    val buildUuid = buildUuid(header) ?: return null

    BinaryImage(path.substringAfterLast('/'), header.toLong(), buildUuid, header.pointed.filetype == MH_EXECUTE.toUInt())
}

/** The UUID the linker gave the image with [header], which its symbol file has too; null when it has none. */
private fun buildUuid(header: CPointer<mach_header_64>): String? {
    //the load commands follow the header, each as long as it says
    var command = (header.toLong() + sizeOf<mach_header_64>()).toCPointer<load_command>() ?: return null
    repeat(header.pointed.ncmds.toInt()) {
        if (command.pointed.cmd == LC_UUID.toUInt()) {
            return uuidText(command.reinterpret<uuid_command>().pointed.uuid)
        }
        command = (command.toLong() + command.pointed.cmdsize.toLong()).toCPointer() ?: return null
    }
    return null
}

/** The sixteen [bytes] of a UUID as text, in capital letters as NSUUID writes it. */
private fun uuidText(bytes: CPointer<UByteVar>): String = buildString(36) {
    for (index in 0 until 16) {
        if (index == 4 || index == 6 || index == 8 || index == 10) {
            append('-')
        }
        append(bytes[index].toString(16).padStart(2, '0'))
    }
}.uppercase()
