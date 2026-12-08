// Aura Relay for Spatial Ascension, Minecraft 1.21.1 / NeoForge.
// Keep the names of Aura Relay's recipes so the recipe book and pack overrides can find them.
const auraRelayReady = () => Platform.isLoaded('balisesperso') && Item.exists('ascension:industrial_circuit')

ServerEvents.recipes(event => {
  if (!auraRelayReady()) return

  const crystals = ['litherite', 'erodium', 'kyronite', 'pladium', 'ionite', 'aethium']
  const processors = [
    'industrial_circuit', 'network_processor', 'quantum_processor',
    'spatial_processor', 'entropic_processor', 'ascension_processor'
  ]

  const shaped = (name, pattern, ingredients) => {
    const id = 'balisesperso:' + name
    event.remove({ id: id })
    event.shaped(id, pattern, ingredients).id(id)
  }

  event.replaceInput({ id: 'balisesperso:beacon_core' }, 'minecraft:beacon', 'ascension:industrial_circuit')

  crystals.forEach((crystal, index) => {
    shaped('controller_' + (index + 1), ['TMT', 'TCT', 'IPN'], {
      T: 'balisesperso:' + crystal + '_block',
      M: 'balisesperso:mica',
      C: 'balisesperso:' + (index === 0 ? 'beacon_core' : 'controller_' + index),
      I: 'balisesperso:interconnect',
      P: 'ascension:' + processors[index],
      N: 'balisesperso:modifier_null'
    })
  })

  event.replaceInput({ id: 'balisesperso:frame_5' }, 'minecraft:nether_star', 'ascension:entropic_casing')
  event.replaceInput({ id: 'balisesperso:frame_6' }, 'minecraft:nether_star', 'ascension:ascension_casing')

  shaped('modifier_creative_flight', ['FPI', 'MNM', 'OLO'], {
    F: 'mekanism:module_gravitational_modulating_unit',
    P: 'ascension:spatial_processor',
    I: 'balisesperso:ionite_crystal',
    M: 'balisesperso:mica',
    N: 'balisesperso:modifier_null',
    O: 'minecraft:leather',
    L: 'balisesperso:lonsdaleite_crystal'
  })
})

ServerEvents.tags('item', event => {
  if (!auraRelayReady() || !Platform.isLoaded('replication')) return
  const excluded = ['skip_calculation', 'cant_be_scanned', 'cant_be_disintegrated']
  excluded.forEach(tag => event.add('replication:' + tag, /^balisesperso:/))
})
