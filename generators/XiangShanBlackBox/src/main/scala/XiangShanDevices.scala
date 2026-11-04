package xiangshanblackbox

import freechips.rocketchip.resources.{
  Description, DeviceSnippet, ResourceAnchors, ResourceBindings,
  ResourceInt, ResourceString, SimpleDevice
}

// This description matches the single-hart MinimalConfig blackbox.
class XiangShanCpuDevice(clockFrequency: BigInt)
    extends SimpleDevice("cpu", Seq("riscv")) {
  override def parent = Some(ResourceAnchors.cpus)

  override def describe(resources: ResourceBindings): Description = {
    val Description(name, properties) = super.describe(resources)
    // Advertise the baseline used for initial Linux bring-up, not V/H.
    val extensions = Seq("i", "m", "a", "f", "d", "c", "zicsr", "zifencei")
    Description(name, properties ++ Map(
      "device_type" -> Seq(ResourceString("cpu")),
      "status" -> Seq(ResourceString("okay")),
      "clock-frequency" -> Seq(ResourceInt(clockFrequency)),
      "riscv,isa" -> Seq(ResourceString("rv64imafdc_zicsr_zifencei")),
      "riscv,isa-base" -> Seq(ResourceString("rv64i")),
      "riscv,isa-extensions" -> extensions.map(ResourceString(_)),
      "mmu-type" -> Seq(ResourceString("riscv,sv48"))
    ))
  }

  val intc = new DeviceSnippet {
    override def parent = Some(XiangShanCpuDevice.this)
    def describe(): Description = Description("interrupt-controller", Map(
      "compatible" -> Seq(ResourceString("riscv,cpu-intc")),
      "interrupt-controller" -> Nil,
      "#interrupt-cells" -> Seq(ResourceInt(1)),
      "#address-cells" -> Seq(ResourceInt(0))
    ))
  }
}
