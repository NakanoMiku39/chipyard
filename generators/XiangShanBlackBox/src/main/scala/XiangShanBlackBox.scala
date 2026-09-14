package xiangshanblackbox

import sys.process._

import chisel3._
import chisel3.util._
import chisel3.experimental.{IntParam, BaseModule}
import freechips.rocketchip.amba.axi4._
import freechips.rocketchip.prci._
import freechips.rocketchip.subsystem.{BaseSubsystem, PBUS}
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
  private val pbus = locateTLBusWrapper(PBUS)

  val xiagnshan = Option.when(p(XiangShanKey)) {
    val domain = LazyModule(new XiangShanAXI4)
    domain.clockNode := pbus.fixedClockNode
    domain
  }
}

class XiangShan extends BlackBox with HasBlackBoxResource {
  override def desiredName: String = "ChipyardXSTileTop"

  val io = IO(new Bundle {
    val clock = Input(Clock())
    val reset = Input(AsyncReset())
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

  override lazy val module = new XiangShanBlackBoxImpl 

  class XiangShanBlackBoxImpl extends Impl {
  val xiangshan = Module(new XiangShan())
      xiangshan.io.clock := clock
      xiangshan.io.reset := reset.asAsyncReset
  }

}
