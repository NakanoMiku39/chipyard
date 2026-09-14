package chipyard

import org.chipsalliance.cde.config.Config

class XiangShanConfig extends Config(
  new xiangshanblackbox.WithXiangShan ++
    new chipyard.NoCoresConfig
)
