package chipyard

import org.chipsalliance.cde.config.Config
import freechips.rocketchip.diplomacy.AddressSet
import freechips.rocketchip.devices.tilelink.{
  BuiltInErrorDeviceParams,
  DevNullParams
}
import freechips.rocketchip.subsystem.SystemBusKey

class WithXiangShanBusErrorDevice extends Config((site, here, up) => {
  case SystemBusKey =>
    up(SystemBusKey).copy(
      errorDevice = Some(
        BuiltInErrorDeviceParams(
          errorParams = DevNullParams(
            address = Seq(AddressSet(0x3000L, 0xfffL)),
            maxAtomic = 8,
            maxTransfer = 4096
          )
        )
      )
    )
})
class XiangShanConfig extends Config(
  new WithXiangShanBusErrorDevice ++
  new chipyard.config.WithUART(address = 0x10020000) ++
  new xiangshanblackbox.WithXiangShan ++
  new chipyard.NoCoresConfig
)
