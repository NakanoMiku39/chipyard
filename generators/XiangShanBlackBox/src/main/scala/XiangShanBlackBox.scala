package xiangshanblackbox

import sys.process._

import chisel3._
import chisel3.util._
import chisel3.experimental.{IntParam, BaseModule}
import freechips.rocketchip.amba.axi4._
import freechips.rocketchip.prci._
import freechips.rocketchip.subsystem.{BaseSubsystem, SBUS}
import org.chipsalliance.cde.config.{Parameters, Field, Config}
import freechips.rocketchip.diplomacy._
import freechips.rocketchip.regmapper.{HasRegMap, RegField}
import freechips.rocketchip.tilelink._
import freechips.rocketchip.util._


import scala.io.Source

case object XiangShanKey extends Field[Boolean](false)

class WithXiangShan extends Config((site, here, up) => {
  case XiangShanKey => true
})

trait CanHaveXiangShan { this: BaseSubsystem =>
  private val sbus = locateTLBusWrapper(SBUS)

  val xiangshan = Option.when(p(XiangShanKey)) {
    val domain = LazyModule(new XiangShanAXI4)
    domain.clockNode := sbus.fixedClockNode

    sbus.coupleFrom("xiangshan-memory") { bus =>
      bus :=
      TLBuffer() :=
      TLFIFOFixer(TLFIFOFixer.all) :=
      TLWidthWidget(32) :=
      AXI4ToTL() :=
      AXI4UserYanker(Some(2)) :=
      AXI4Fragmenter() :=
      domain.memoryNode
    }

    sbus.coupleFrom("xiangshan-mmio") { bus =>
      bus :=
      TLBuffer() :=
      TLFIFOFixer(TLFIFOFixer.all) :=
      TLWidthWidget(8) :=
      AXI4ToTL() :=
      AXI4UserYanker(Some(2)) :=
      AXI4Fragmenter() :=
      domain.mmioNode
    }

    domain
  }
}

class XiangShan extends BlackBox with HasBlackBoxResource {
  override def desiredName: String = "XSBB_ChipyardXSTileTop"

  val io = IO(new Bundle {
    val clock = Input(Clock())
    val reset = Input(AsyncReset())
    val io_hartId = Input(UInt(6.W))
    val io_hartResetReq = Input(Bool())
    val io_reset_vector = Input(UInt(48.W))
    
    val memory_awready = Input(Bool())
    val memory_wready = Input(Bool())
    val memory_bvalid = Input(Bool())
    val memory_bid = Input(UInt(6.W))
    val memory_bresp = Input(UInt(2.W))
    val memory_arready = Input(Bool())
    val memory_rvalid = Input(Bool())
    val memory_rid = Input(UInt(6.W))
    val memory_rdata = Input(UInt(256.W))
    val memory_rresp = Input(UInt(2.W))
    val memory_rlast = Input(Bool())

    val memory_awvalid = Output(Bool())
    val memory_awid = Output(UInt(6.W))
    val memory_awaddr = Output(UInt(48.W))
    val memory_awlen = Output(UInt(8.W))
    val memory_awsize = Output(UInt(3.W))
    val memory_awburst = Output(UInt(2.W))
    val memory_awlock = Output(Bool())
    val memory_awcache = Output(UInt(4.W))
    val memory_awprot = Output(UInt(3.W))
    val memory_awqos = Output(UInt(4.W))
    val memory_wvalid = Output(Bool())
    val memory_wdata = Output(UInt(256.W))
    val memory_wstrb = Output(UInt(32.W))
    val memory_wlast = Output(Bool())
    val memory_bready = Output(Bool())
    val memory_arvalid = Output(Bool())
    val memory_arid = Output(UInt(6.W))
    val memory_araddr = Output(UInt(48.W))
    val memory_arlen = Output(UInt(8.W))
    val memory_arsize = Output(UInt(3.W))
    val memory_arburst = Output(UInt(2.W))
    val memory_arlock = Output(Bool())
    val memory_arcache = Output(UInt(4.W))
    val memory_arprot = Output(UInt(3.W))
    val memory_arqos = Output(UInt(4.W))
    val memory_rready = Output(Bool())

    val mmio_awready = Input(Bool())
    val mmio_wready = Input(Bool())
    val mmio_bvalid = Input(Bool())
    val mmio_bid = Input(UInt(5.W))
    val mmio_bresp = Input(UInt(2.W))
    val mmio_arready = Input(Bool())
    val mmio_rvalid = Input(Bool())
    val mmio_rid = Input(UInt(5.W))
    val mmio_rdata = Input(UInt(64.W))
    val mmio_rresp = Input(UInt(2.W))
    val mmio_rlast = Input(Bool())

    val mmio_awvalid = Output(Bool())
    val mmio_awid = Output(UInt(5.W))
    val mmio_awaddr = Output(UInt(31.W))
    val mmio_awlen = Output(UInt(8.W))
    val mmio_awsize = Output(UInt(3.W))
    val mmio_awburst = Output(UInt(2.W))
    val mmio_awlock = Output(Bool())
    val mmio_awcache = Output(UInt(4.W))
    val mmio_awprot = Output(UInt(3.W))
    val mmio_awqos = Output(UInt(4.W))
    val mmio_wvalid = Output(Bool())
    val mmio_wdata = Output(UInt(64.W))
    val mmio_wstrb = Output(UInt(8.W))
    val mmio_wlast = Output(Bool())
    val mmio_bready = Output(Bool())
    val mmio_arvalid = Output(Bool())
    val mmio_arid = Output(UInt(5.W))
    val mmio_araddr = Output(UInt(31.W))
    val mmio_arlen = Output(UInt(8.W))
    val mmio_arsize = Output(UInt(3.W))
    val mmio_arburst = Output(UInt(2.W))
    val mmio_arlock = Output(Bool())
    val mmio_arcache = Output(UInt(4.W))
    val mmio_arprot = Output(UInt(3.W))
    val mmio_arqos = Output(UInt(4.W))
    val mmio_rready = Output(Bool())



    // val io_msiInfo = Input(ValidIO(UInt(13.W)))
    // val io_msiInfo_valid = Input(Bool())
    // val io_msiInfo_bits = Input(UInt(13.W))
    
    // val io_debugTopDown_l3MissMatch = Input(Bool())
    // val io_l3Miss = Input(Bool())
    
    
    // val io_cpu_wfi = Output(Bool())
    // val io_cpu_crtical_error = Output(Bool())
    // val io_hartIsInReset = Output(Bool())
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

class XiangShanAXI4()(implicit p: Parameters)
    extends ClockSinkDomain(ClockSinkParameters())(p) {

 
  // MMIO and memory
  val mmioNode = AXI4MasterNode(Seq(
    AXI4MasterPortParameters(
      masters = Seq(
        AXI4MasterParameters(
          name = "xiangshan-mmio",
          id = IdRange(0, 32),
          aligned = true,
          maxFlight = Some(32)
        )
      )
    )
  ))

  val memoryNode = AXI4MasterNode(Seq(
    AXI4MasterPortParameters(
      masters = Seq(
        AXI4MasterParameters(
          name = "xiangshan-memory",
          id = IdRange(0, 64),
          aligned = true,
          maxFlight = Some(64)
        )
      )
    )
  ))

  override lazy val module = new XiangShanBlackBoxImpl

  class XiangShanBlackBoxImpl extends Impl {
    val xiangshan = Module(new XiangShan())
    
    xiangshan.io.clock := clock
    xiangshan.io.reset := reset.asAsyncReset

    xiangshan.io.io_hartId := 0.U
    xiangshan.io.io_hartResetReq := false.B
    xiangshan.io.io_reset_vector := 0x80000000L.U(48.W)
    
    val (memoryAXI, _) = memoryNode.out.head
    val (mmioAXI, _) = mmioNode.out.head

    xiangshan.io.memory_awready := memoryAXI.aw.ready
    xiangshan.io.memory_wready := memoryAXI.w.ready
    xiangshan.io.memory_bvalid := memoryAXI.b.valid
    xiangshan.io.memory_bid := memoryAXI.b.bits.id
    xiangshan.io.memory_bresp := memoryAXI.b.bits.resp
    xiangshan.io.memory_arready := memoryAXI.ar.ready
    xiangshan.io.memory_rvalid := memoryAXI.r.valid
    xiangshan.io.memory_rid := memoryAXI.r.bits.id
    xiangshan.io.memory_rdata := memoryAXI.r.bits.data
    xiangshan.io.memory_rresp := memoryAXI.r.bits.resp
    xiangshan.io.memory_rlast := memoryAXI.r.bits.last
    
    memoryAXI.aw.valid := xiangshan.io.memory_awvalid
    memoryAXI.aw.bits.id := xiangshan.io.memory_awid
    memoryAXI.aw.bits.addr := xiangshan.io.memory_awaddr
    memoryAXI.aw.bits.len := xiangshan.io.memory_awlen
    memoryAXI.aw.bits.size := xiangshan.io.memory_awsize
    memoryAXI.aw.bits.burst := xiangshan.io.memory_awburst
    memoryAXI.aw.bits.lock := xiangshan.io.memory_awlock
    memoryAXI.aw.bits.cache := xiangshan.io.memory_awcache
    memoryAXI.aw.bits.prot := xiangshan.io.memory_awprot
    memoryAXI.aw.bits.qos := xiangshan.io.memory_awqos
    memoryAXI.w.valid := xiangshan.io.memory_wvalid
    memoryAXI.w.bits.data := xiangshan.io.memory_wdata
    memoryAXI.w.bits.strb := xiangshan.io.memory_wstrb
    memoryAXI.w.bits.last := xiangshan.io.memory_wlast
    memoryAXI.b.ready := xiangshan.io.memory_bready
    memoryAXI.ar.valid := xiangshan.io.memory_arvalid
    memoryAXI.ar.bits.id := xiangshan.io.memory_arid
    memoryAXI.ar.bits.addr := xiangshan.io.memory_araddr
    memoryAXI.ar.bits.len := xiangshan.io.memory_arlen
    memoryAXI.ar.bits.size := xiangshan.io.memory_arsize
    memoryAXI.ar.bits.burst := xiangshan.io.memory_arburst
    memoryAXI.ar.bits.lock := xiangshan.io.memory_arlock
    memoryAXI.ar.bits.cache := xiangshan.io.memory_arcache
    memoryAXI.ar.bits.prot := xiangshan.io.memory_arprot
    memoryAXI.ar.bits.qos := xiangshan.io.memory_arqos
    memoryAXI.r.ready := xiangshan.io.memory_rready

    xiangshan.io.mmio_awready := mmioAXI.aw.ready
    xiangshan.io.mmio_wready := mmioAXI.w.ready
    xiangshan.io.mmio_bvalid := mmioAXI.b.valid
    xiangshan.io.mmio_bid := mmioAXI.b.bits.id
    xiangshan.io.mmio_bresp := mmioAXI.b.bits.resp
    xiangshan.io.mmio_arready := mmioAXI.ar.ready
    xiangshan.io.mmio_rvalid := mmioAXI.r.valid
    xiangshan.io.mmio_rid := mmioAXI.r.bits.id
    xiangshan.io.mmio_rdata := mmioAXI.r.bits.data
    xiangshan.io.mmio_rresp := mmioAXI.r.bits.resp
    xiangshan.io.mmio_rlast := mmioAXI.r.bits.last
    
    mmioAXI.aw.valid := xiangshan.io.mmio_awvalid
    mmioAXI.aw.bits.id := xiangshan.io.mmio_awid
    mmioAXI.aw.bits.addr := xiangshan.io.mmio_awaddr
    mmioAXI.aw.bits.len := xiangshan.io.mmio_awlen
    mmioAXI.aw.bits.size := xiangshan.io.mmio_awsize
    mmioAXI.aw.bits.burst := xiangshan.io.mmio_awburst
    mmioAXI.aw.bits.lock := xiangshan.io.mmio_awlock
    mmioAXI.aw.bits.cache := xiangshan.io.mmio_awcache
    mmioAXI.aw.bits.prot := xiangshan.io.mmio_awprot
    mmioAXI.aw.bits.qos := xiangshan.io.mmio_awqos
    mmioAXI.w.valid := xiangshan.io.mmio_wvalid
    mmioAXI.w.bits.data := xiangshan.io.mmio_wdata
    mmioAXI.w.bits.strb := xiangshan.io.mmio_wstrb
    mmioAXI.w.bits.last := xiangshan.io.mmio_wlast
    mmioAXI.b.ready := xiangshan.io.mmio_bready
    mmioAXI.ar.valid := xiangshan.io.mmio_arvalid
    mmioAXI.ar.bits.id := xiangshan.io.mmio_arid
    mmioAXI.ar.bits.addr := xiangshan.io.mmio_araddr
    mmioAXI.ar.bits.len := xiangshan.io.mmio_arlen
    mmioAXI.ar.bits.size := xiangshan.io.mmio_arsize
    mmioAXI.ar.bits.burst := xiangshan.io.mmio_arburst
    mmioAXI.ar.bits.lock := xiangshan.io.mmio_arlock
    mmioAXI.ar.bits.cache := xiangshan.io.mmio_arcache
    mmioAXI.ar.bits.prot := xiangshan.io.mmio_arprot
    mmioAXI.ar.bits.qos := xiangshan.io.mmio_arqos
    mmioAXI.r.ready := xiangshan.io.mmio_rready
    // xiangshan.io.io_msiInfo_valid := false.B
    // xiangshan.io.io_msiInfo_bits := 0.U
    
    // xiangshan.io.io_debugTopDown_l3MissMatch := false.B
    // xiangshan.io.io_l3Miss := false.B

    
    // xiangshan.io.io_cpu_wfi = Output(Bool())
    // xiangshan.io.io_cpu_crtical_error = Output(Bool())
    
    // xiangshan.io.io_hartIsInReset = Output(Bool())
    withClockAndReset(clock, reset) {
      val debugCycle = RegInit(0.U(64.W))
      debugCycle := debugCycle + 1.U

      when(memoryAXI.ar.fire) {
        printf(
          p"[XS-MEM][cycle=${debugCycle}] AR " +
            p"id=${memoryAXI.ar.bits.id} " +
            p"addr=0x${Hexadecimal(memoryAXI.ar.bits.addr)} " +
            p"len=${memoryAXI.ar.bits.len} " +
            p"size=${memoryAXI.ar.bits.size} " +
            p"burst=${memoryAXI.ar.bits.burst}\n"
        )
      }

      when(memoryAXI.r.fire) {
        printf(
          p"[XS-MEM][cycle=${debugCycle}] R " +
            p"id=${memoryAXI.r.bits.id} " +
            p"data=0x${Hexadecimal(memoryAXI.r.bits.data)} " +
            p"resp=${memoryAXI.r.bits.resp} " +
            p"last=${memoryAXI.r.bits.last}\n"
        )
      }

      when(memoryAXI.aw.fire) {
        printf(
          p"[XS-MEM][cycle=${debugCycle}] AW " +
            p"id=${memoryAXI.aw.bits.id} " +
            p"addr=0x${Hexadecimal(memoryAXI.aw.bits.addr)} " +
            p"len=${memoryAXI.aw.bits.len} " +
            p"size=${memoryAXI.aw.bits.size} " +
            p"burst=${memoryAXI.aw.bits.burst}\n"
        )
      }


      when(memoryAXI.w.fire) {
        printf(
          p"[XS-MEM][cycle=${debugCycle}] W " +
            p"data=0x${Hexadecimal(memoryAXI.w.bits.data)} " +
            p"strb=0x${Hexadecimal(memoryAXI.w.bits.strb)} " +
            p"last=${memoryAXI.w.bits.last}\n"
        )
      }

      when(memoryAXI.b.fire) {
        printf(
          p"[XS-MEM][cycle=${debugCycle}] B " +
            p"id=${memoryAXI.b.bits.id} " +
            p"resp=${memoryAXI.b.bits.resp}\n"
        )
      }
    }

  }
}
