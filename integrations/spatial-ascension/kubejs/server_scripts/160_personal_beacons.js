// Personal Beacons for Spatial Ascension, Minecraft 1.21.1 / NeoForge.
// Keep recipe IDs stable so the recipe book and pack overrides can find them.
const personalBeaconsReady = () => Platform.isLoaded('personalbeacons') && Item.exists('ascension:industrial_circuit')

ServerEvents.recipes(event => {
  if (!personalBeaconsReady()) return

  const crystals = ['litherite', 'erodium', 'kyronite', 'pladium', 'ionite', 'aethium']
  const processors = [
    'industrial_circuit', 'network_processor', 'quantum_processor',
    'spatial_processor', 'entropic_processor', 'ascension_processor'
  ]

  const shaped = (name, pattern, ingredients) => {
    const id = 'personalbeacons:' + name
    event.remove({ id: id })
    event.shaped(id, pattern, ingredients).id(id)
  }

  event.replaceInput({ id: 'personalbeacons:beacon_core' }, 'minecraft:beacon', 'ascension:industrial_circuit')

  crystals.forEach((crystal, index) => {
    shaped('controller_' + (index + 1), ['TMT', 'TCT', 'IPN'], {
      T: 'personalbeacons:' + crystal + '_block',
      M: 'personalbeacons:mica',
      C: 'personalbeacons:' + (index === 0 ? 'beacon_core' : 'controller_' + index),
      I: 'personalbeacons:interconnect',
      P: 'ascension:' + processors[index],
      N: 'personalbeacons:modifier_null'
    })
  })

  event.replaceInput({ id: 'personalbeacons:frame_5' }, 'minecraft:nether_star', 'ascension:entropic_casing')
  event.replaceInput({ id: 'personalbeacons:frame_6' }, 'minecraft:nether_star', 'ascension:ascension_casing')

  shaped('modifier_creative_flight', ['FPI', 'MNM', 'OLO'], {
    F: 'mekanism:module_gravitational_modulating_unit',
    P: 'ascension:spatial_processor',
    I: 'personalbeacons:ionite_crystal',
    M: 'personalbeacons:mica',
    N: 'personalbeacons:modifier_null',
    O: 'minecraft:leather',
    L: 'personalbeacons:lonsdaleite_crystal'
  })

  const actionModules = [
    'shock_absorber', 'filtered_magnet', 'purge',
    'elytra_thrust', 'adaptive_armor', 'emergency_recall'
  ]
  actionModules.forEach((module, index) => {
    const id = 'personalbeacons:modifier_' + module
    const processor = 'ascension:' + processors[index]
    if (Item.exists(id) && Item.exists(processor)) {
      event.replaceInput({ id: id }, 'personalbeacons:interconnect', processor)
    }
  })
  if (Item.exists('personalbeacons:terminal')) {
    event.replaceInput({ id: 'personalbeacons:terminal' }, 'personalbeacons:interconnect', 'ascension:industrial_circuit')
  }
})

ServerEvents.tags('item', event => {
  if (!personalBeaconsReady() || !Platform.isLoaded('replication')) return
  const excluded = ['skip_calculation', 'cant_be_scanned', 'cant_be_disintegrated']
  excluded.forEach(tag => event.add('replication:' + tag, /^personalbeacons:/))
})
