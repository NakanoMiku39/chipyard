package xiangshanblackbox

import chisel3._
import chisel3.util._
import freechips.rocketchip.prci._
import freechips.rocketchip.subsystem.{BaseSubsystem, SBUS, SystemBusKey}
import freechips.rocketchip.devices.tilelink.{
  CanHavePeripheryCLINT, CLINTAttachKey, CLINTAttachParams,
  CLINTKey, CLINTParams, CanHavePeripheryPLIC, PLICAttachKey,
  PLICAttachParams, PLICKey, PLICParams
}
import freechips.rocketchip.interrupts.{IntSinkNode, IntSinkPortSimple}
import freechips.rocketchip.resources.{
  Resource, ResourceAddress, ResourceBinding, ResourceInt
}
import org.chipsalliance.cde.config.{Parameters, Field, Config}
import freechips.rocketchip.diplomacy._
import freechips.rocketchip.tilelink._
import freechips.rocketchip.util._

import scala.io.Source

case object XiangShanKey extends Field[Boolean](false)

class WithXiangShan extends Config((site, here, up) => {
  case XiangShanKey => true
  case CLINTKey => Some(CLINTParams())
  case CLINTAttachKey => CLINTAttachParams(slaveWhere = SBUS)
  case PLICKey => Some(PLICParams(maxHarts = 2))
  case PLICAttachKey => PLICAttachParams(slaveWhere = SBUS)
})

trait CanHaveXiangShan {
  this: BaseSubsystem with CanHavePeripheryCLINT with CanHavePeripheryPLIC =>
  private val sbus = locateTLBusWrapper(SBUS)

  val xiangshan = Option.when(p(XiangShanKey)) {
    require(clintOpt.nonEmpty, "XiangShan requires a CLINT")
    require(p(CLINTKey).get.baseAddress == 0x02000000L,
      "XiangShan RTL expects CLINT at 0x02000000")
    require(p(CLINTAttachKey).slaveWhere == SBUS,
      "CLINT and XiangShan must share the sbus clock domain")
    require(plicOpt.nonEmpty, "XiangShan requires a PLIC")
    require(p(PLICKey).get.address == AddressSet(0x0c000000L, 0x3fffffL),
      "XiangShan RTL expects a 4 MiB PLIC window at 0x0c000000")
    require(p(PLICAttachKey).slaveWhere == SBUS,
      "PLIC and XiangShan must share the sbus clock domain")
    val clint = clintOpt.get
    val plic = plicOpt.get
    val clintDomain = clintDomainOpt.get
    val clintTimeSource = clintDomain {
      val source = BundleBridgeSource(() => UInt(64.W))
      InModuleBody {
        require(clint.intnode.out.size == 1,
          "XiangShan CLINT integration supports only hart 0")
        source.bundle := clint.module.io.time
      }
      source
    }
    val domain = LazyModule(new XiangShanTileLink)
    domain.clockNode := sbus.fixedClockNode
    domain.clintIntNode := clint.intnode
    domain.clintTimeNode := clintTimeSource
    // Context order is part of the PLIC register map and the device tree.
    domain.plicIntNode := plic.intnode // context 0: machine external interrupt
    domain.plicIntNode := plic.intnode // context 1: supervisor external interrupt
    InModuleBody {
      require(plic.nHarts == 2, "XiangShan PLIC requires M/S contexts for hart 0")
    }

    sbus.coupleFrom("xiangshan-dcache") { bus =>
      bus := TLBuffer() := TLWidthWidget(32) := domain.dcacheNode
    }
    sbus.coupleFrom("xiangshan-other") { bus =>
      bus := TLBuffer() := TLWidthWidget(32) := domain.otherNode
    }

    domain
  }
}

class XiangShan extends BlackBox with HasBlackBoxResource {
  override def desiredName: String = "XSBB_ChipyardXSTileTop"

  // Port names and widths match top.ChipyardXSTileTop's flattened RTL interface.
  val io = IO(new Bundle {
    val clock = Input(Clock())
    val reset = Input(AsyncReset())
    val io_hartId = Input(UInt(6.W))
    val io_reset_vector = Input(UInt(48.W))
    val io_msip = Input(Bool())
    val io_mtip = Input(Bool())
    val io_meip = Input(Bool())
    val io_seip = Input(Bool())
    val io_clintTime_valid = Input(Bool())
    val io_clintTime_bits = Input(UInt(64.W))

    val dcache_a_ready = Input(Bool())
    val dcache_a_valid = Output(Bool())
    val dcache_a_bits_opcode = Output(UInt(4.W))
    val dcache_a_bits_param = Output(UInt(3.W))
    val dcache_a_bits_size = Output(UInt(3.W))
    val dcache_a_bits_source = Output(UInt(6.W))
    val dcache_a_bits_address = Output(UInt(32.W))
    val dcache_a_bits_echo_isKeyword = Output(Bool())
    val dcache_a_bits_mask = Output(UInt(32.W))
    val dcache_a_bits_data = Output(UInt(256.W))
    val dcache_a_bits_corrupt = Output(Bool())

    val dcache_b_ready = Output(Bool())
    val dcache_b_valid = Input(Bool())
    val dcache_b_bits_opcode = Input(UInt(3.W))
    val dcache_b_bits_param = Input(UInt(2.W))
    val dcache_b_bits_size = Input(UInt(3.W))
    val dcache_b_bits_source = Input(UInt(6.W))
    val dcache_b_bits_address = Input(UInt(32.W))
    val dcache_b_bits_mask = Input(UInt(32.W))
    val dcache_b_bits_data = Input(UInt(256.W))
    val dcache_b_bits_corrupt = Input(Bool())

    val dcache_c_ready = Input(Bool())
    val dcache_c_valid = Output(Bool())
    val dcache_c_bits_opcode = Output(UInt(3.W))
    val dcache_c_bits_param = Output(UInt(3.W))
    val dcache_c_bits_size = Output(UInt(3.W))
    val dcache_c_bits_source = Output(UInt(6.W))
    val dcache_c_bits_address = Output(UInt(32.W))
    val dcache_c_bits_echo_isKeyword = Output(Bool())
    val dcache_c_bits_data = Output(UInt(256.W))
    val dcache_c_bits_corrupt = Output(Bool())

    val dcache_d_ready = Output(Bool())
    val dcache_d_valid = Input(Bool())
    val dcache_d_bits_opcode = Input(UInt(4.W))
    val dcache_d_bits_param = Input(UInt(2.W))
    val dcache_d_bits_size = Input(UInt(3.W))
    val dcache_d_bits_source = Input(UInt(6.W))
    val dcache_d_bits_sink = Input(UInt(2.W))
    val dcache_d_bits_denied = Input(Bool())
    val dcache_d_bits_echo_isKeyword = Input(Bool())
    val dcache_d_bits_data = Input(UInt(256.W))
    val dcache_d_bits_corrupt = Input(Bool())

    val dcache_e_ready = Input(Bool())
    val dcache_e_valid = Output(Bool())
    val dcache_e_bits_sink = Output(UInt(2.W))

    val other_a_ready = Input(Bool())
    val other_a_valid = Output(Bool())
    val other_a_bits_opcode = Output(UInt(4.W))
    val other_a_bits_param = Output(UInt(3.W))
    val other_a_bits_size = Output(UInt(3.W))
    val other_a_bits_source = Output(UInt(6.W))
    val other_a_bits_address = Output(UInt(32.W))
    val other_a_bits_mask = Output(UInt(32.W))
    val other_a_bits_data = Output(UInt(256.W))
    val other_a_bits_corrupt = Output(Bool())

    val other_d_ready = Output(Bool())
    val other_d_valid = Input(Bool())
    val other_d_bits_opcode = Input(UInt(4.W))
    val other_d_bits_param = Input(UInt(2.W))
    val other_d_bits_size = Input(UInt(3.W))
    val other_d_bits_source = Input(UInt(6.W))
    val other_d_bits_sink = Input(Bool())
    val other_d_bits_denied = Input(Bool())
    val other_d_bits_data = Input(UInt(256.W))
    val other_d_bits_corrupt = Input(Bool())
  })

  private val fileList = Source.fromResource("vsrc/filelist.f")
  private val rtlFiles =
    try {
      fileList
        .getLines()
        .map(_.trim)
        .filter(line => line.nonEmpty && !line.startsWith("#"))
        .map(_.stripPrefix("/"))
        .toVector
    } finally {
      fileList.close()
    }

  rtlFiles.foreach { file => addResource(s"/vsrc/$file") }
}

class XiangShanTileLink()(implicit p: Parameters)
    extends ClockSinkDomain(ClockSinkParameters())(p) {

  val clintIntNode = IntSinkNode(IntSinkPortSimple())
  val clintTimeNode = BundleBridgeSink[UInt]()
  val plicIntNode = IntSinkNode(IntSinkPortSimple(ports = 2))

  val cpuDevice = new XiangShanCpuDevice(p(SystemBusKey).dtsFrequency.get)
  ResourceBinding {
    Resource(cpuDevice, "reg").bind(ResourceAddress(0))
    val clintSources = clintIntNode.edges.in.head.source.sources
    clintSources.foreach { source =>
      (source.range.start until source.range.end).foreach { index =>
        source.resources.foreach { resource =>
          resource.bind(cpuDevice.intc, ResourceInt(Seq(3, 7)(index)))
        }
      }
    }
    require(plicIntNode.edges.in.size == 2)
    plicIntNode.edges.in.zip(Seq(11, 9)).foreach { case (edge, irq) =>
      require(edge.source.num == 1)
      edge.source.sources.flatMap(_.resources).foreach { resource =>
        resource.bind(cpuDevice.intc, ResourceInt(irq))
      }
    }
  }

  // MinimalConfig: 16 miss entries + 18 release entries + 2 reserved IDs.
  val dcacheNode = TLClientNode(Seq(TLMasterPortParameters.v1(
    clients = Seq(TLMasterParameters.v1(
      name = "xiangshan-dcache",
      sourceId = IdRange(0, 36),
      visibility = Seq(AddressSet(0x80000000L, 0x0fffffffL)),
      supportsProbe = TransferSizes(64, 64)
    ))
  )))

  // Reserve the full six-bit source space of the internal ICache/PTW/uncache xbar.
  val otherNode = TLClientNode(Seq(TLMasterPortParameters.v1(
    clients = Seq(TLMasterParameters.v1(
      name = "xiangshan-other",
      sourceId = IdRange(0, 64),
      visibility = Seq(
        AddressSet(0x80000000L, 0x0fffffffL),
        AddressSet(0x02000000L, 0xffffL),
        AddressSet(0x0c000000L, 0x3fffffL),
        AddressSet(0x10020000L, 0xfffL),
        AddressSet(0x3000L, 0xfffL)
      )
    ))
  )))

  override lazy val module = new XiangShanBlackBoxImpl

  class XiangShanBlackBoxImpl extends Impl {
    val xiangshan = Module(new XiangShan)
    val (dcache, dcacheEdge) = dcacheNode.out.head
    val (other, _) = otherNode.out.head

    // Reject incompatible downstream configurations instead of truncating IDs.
    require(dcache.params.hasBCE, "XiangShan DCache requires coherent TileLink")
    require(!other.params.hasBCE, "XiangShan other port only implements A/D")
    require(dcache.params.sinkBits == 2, "XiangShan RTL expects two-bit Grant sink IDs")
    require(dcacheEdge.manager.endSinkId == 4, "XiangShan RTL expects four sink IDs")
    Seq(dcache, other).foreach { bus =>
      require(bus.params.dataBits == 256)
      require(bus.params.addressBits <= 32)
      require(bus.params.sourceBits == 6)
      require(bus.params.requestFields.isEmpty)
    }

    xiangshan.io.clock := clock
    xiangshan.io.reset := reset.asAsyncReset
    xiangshan.io.io_hartId := 0.U
    xiangshan.io.io_reset_vector := 0x80000000L.U(48.W)

    val clintInterrupts = clintIntNode.in.head._1
    require(clintInterrupts.size == 2)
    xiangshan.io.io_msip := clintInterrupts(0)
    xiangshan.io.io_mtip := clintInterrupts(1)
    xiangshan.io.io_clintTime_valid := true.B
    xiangshan.io.io_clintTime_bits := clintTimeNode.bundle
    require(plicIntNode.in.size == 2)
    xiangshan.io.io_meip := plicIntNode.in(0)._1(0)
    xiangshan.io.io_seip := plicIntNode.in(1)._1(0)

    xiangshan.io.dcache_a_ready := dcache.a.ready
    dcache.a.valid := xiangshan.io.dcache_a_valid
    // HasCMO must be false in the generated RTL. Standard opcodes fit in 3 bits.
    dcache.a.bits.opcode := xiangshan.io.dcache_a_bits_opcode(2, 0)
    dcache.a.bits.param := xiangshan.io.dcache_a_bits_param
    dcache.a.bits.size := xiangshan.io.dcache_a_bits_size
    dcache.a.bits.source := xiangshan.io.dcache_a_bits_source
    dcache.a.bits.address := xiangshan.io.dcache_a_bits_address
    dcache.a.bits.mask := xiangshan.io.dcache_a_bits_mask
    dcache.a.bits.data := xiangshan.io.dcache_a_bits_data
    dcache.a.bits.corrupt := xiangshan.io.dcache_a_bits_corrupt

    dcache.b.ready := xiangshan.io.dcache_b_ready
    xiangshan.io.dcache_b_valid := dcache.b.valid
    xiangshan.io.dcache_b_bits_opcode := dcache.b.bits.opcode
    xiangshan.io.dcache_b_bits_param := dcache.b.bits.param
    xiangshan.io.dcache_b_bits_size := dcache.b.bits.size
    xiangshan.io.dcache_b_bits_source := dcache.b.bits.source
    xiangshan.io.dcache_b_bits_address := dcache.b.bits.address
    xiangshan.io.dcache_b_bits_mask := dcache.b.bits.mask
    // Standard Probe data is unspecified. XS interprets bits [2:1] as alias and
    // bit 0 as a force-data hint. No alias is configured; dirty lines still reply
    // with ProbeAckData without the force-data hint.
    xiangshan.io.dcache_b_bits_data := 0.U
    xiangshan.io.dcache_b_bits_corrupt := dcache.b.bits.corrupt

    xiangshan.io.dcache_c_ready := dcache.c.ready
    dcache.c.valid := xiangshan.io.dcache_c_valid
    dcache.c.bits.opcode := xiangshan.io.dcache_c_bits_opcode
    dcache.c.bits.param := xiangshan.io.dcache_c_bits_param
    dcache.c.bits.size := xiangshan.io.dcache_c_bits_size
    dcache.c.bits.source := xiangshan.io.dcache_c_bits_source
    dcache.c.bits.address := xiangshan.io.dcache_c_bits_address
    dcache.c.bits.data := xiangshan.io.dcache_c_bits_data
    dcache.c.bits.corrupt := xiangshan.io.dcache_c_bits_corrupt

    dcache.d.ready := xiangshan.io.dcache_d_ready
    xiangshan.io.dcache_d_valid := dcache.d.valid
    xiangshan.io.dcache_d_bits_opcode := Cat(0.U(1.W), dcache.d.bits.opcode)
    xiangshan.io.dcache_d_bits_param := dcache.d.bits.param
    xiangshan.io.dcache_d_bits_size := dcache.d.bits.size
    xiangshan.io.dcache_d_bits_source := dcache.d.bits.source
    xiangshan.io.dcache_d_bits_sink := dcache.d.bits.sink
    xiangshan.io.dcache_d_bits_denied := dcache.d.bits.denied
    xiangshan.io.dcache_d_bits_echo_isKeyword := false.B
    xiangshan.io.dcache_d_bits_data := dcache.d.bits.data
    xiangshan.io.dcache_d_bits_corrupt := dcache.d.bits.corrupt

    xiangshan.io.dcache_e_ready := dcache.e.ready
    dcache.e.valid := xiangshan.io.dcache_e_valid
    dcache.e.bits.sink := xiangshan.io.dcache_e_bits_sink

    xiangshan.io.other_a_ready := other.a.ready
    other.a.valid := xiangshan.io.other_a_valid
    other.a.bits.opcode := xiangshan.io.other_a_bits_opcode(2, 0)
    other.a.bits.param := xiangshan.io.other_a_bits_param
    other.a.bits.size := xiangshan.io.other_a_bits_size
    other.a.bits.source := xiangshan.io.other_a_bits_source
    other.a.bits.address := xiangshan.io.other_a_bits_address
    other.a.bits.mask := xiangshan.io.other_a_bits_mask
    other.a.bits.data := xiangshan.io.other_a_bits_data
    other.a.bits.corrupt := xiangshan.io.other_a_bits_corrupt

    other.d.ready := xiangshan.io.other_d_ready
    xiangshan.io.other_d_valid := other.d.valid
    xiangshan.io.other_d_bits_opcode := Cat(0.U(1.W), other.d.bits.opcode)
    xiangshan.io.other_d_bits_param := other.d.bits.param
    xiangshan.io.other_d_bits_size := other.d.bits.size
    xiangshan.io.other_d_bits_source := other.d.bits.source
    // AccessAck/AccessAckData do not allocate sink IDs or require E-channel ACKs.
    xiangshan.io.other_d_bits_sink := false.B
    xiangshan.io.other_d_bits_denied := other.d.bits.denied
    xiangshan.io.other_d_bits_data := other.d.bits.data
    xiangshan.io.other_d_bits_corrupt := other.d.bits.corrupt

    withClockAndReset(clock, reset) {
      // These are interface contract checks, not substitutes for CMO/alias support.
      when(dcache.a.valid) {
        assert(!xiangshan.io.dcache_a_bits_opcode(3), "Unsupported XiangShan CMO opcode")
        assert(!xiangshan.io.dcache_a_bits_echo_isKeyword, "Critical-word-first is not supported")
      }
      when(dcache.b.valid) {
        assert(dcache.b.bits.opcode === TLMessages.Probe)
        assert(dcache.b.bits.size === 6.U)
      }
      when(other.a.valid) {
        assert(xiangshan.io.other_a_bits_opcode === TLMessages.Get ||
          xiangshan.io.other_a_bits_opcode === TLMessages.PutFullData ||
          xiangshan.io.other_a_bits_opcode === TLMessages.PutPartialData)
      }
      Seq(dcache, other).foreach { bus =>
        when(bus.d.valid) {
          assert(bus.d.bits.size <= 6.U, "Response exceeds the blackbox's 64-byte transfer limit")
        }
      }
      when(other.d.valid) {
        assert(other.d.bits.opcode === TLMessages.AccessAck ||
          other.d.bits.opcode === TLMessages.AccessAckData)
      }

      val debugCycle = RegInit(0.U(64.W))
      debugCycle := debugCycle + 1.U
      Seq("DCACHE" -> dcache, "OTHER" -> other).foreach { case (name, bus) =>
        when(bus.a.fire) {
          printf(s"[XS-$name][cycle=%d] A opcode=%d source=%d addr=0x%x size=%d data=0x%x\n",
            debugCycle, bus.a.bits.opcode, bus.a.bits.source, bus.a.bits.address,
            bus.a.bits.size, bus.a.bits.data)
        }
        when(bus.d.fire) {
          printf(s"[XS-$name][cycle=%d] D opcode=%d source=%d sink=%d denied=%d data=0x%x\n",
            debugCycle, bus.d.bits.opcode, bus.d.bits.source, bus.d.bits.sink,
            bus.d.bits.denied, bus.d.bits.data)
        }
      }
      when(dcache.b.fire) {
        printf("[XS-DCACHE][cycle=%d] B addr=0x%x param=%d\n",
          debugCycle, dcache.b.bits.address, dcache.b.bits.param)
      }
      when(dcache.c.fire) {
        printf("[XS-DCACHE][cycle=%d] C opcode=%d source=%d addr=0x%x param=%d data=0x%x\n",
          debugCycle, dcache.c.bits.opcode, dcache.c.bits.source,
          dcache.c.bits.address, dcache.c.bits.param, dcache.c.bits.data)
      }
      when(dcache.e.fire) {
        printf("[XS-DCACHE][cycle=%d] E sink=%d\n", debugCycle, dcache.e.bits.sink)
      }
    }
  }
}
