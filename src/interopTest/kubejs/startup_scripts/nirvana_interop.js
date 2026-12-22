StartupEvents.registry('tconsnirvana:material', event => {
    event.create('kubejs:port_crystal')
        .color(0xA77CE3).craftable(true).head(600, 6, 5, 2)
        .handle(1, 40).extra(75).item('minecraft:echo_shard', 1)
        .castingFluid('tconsnirvana:venom').trait('kubejs:port_edge', 1)
    console.info('[NIRVANA-INTEROP] registered port_crystal with forward trait and venom fluid')
})

StartupEvents.registry('tconsnirvana:trait', event => {
    event.create('kubejs:port_edge')
        .maxLevel(3).priority(100).stacking('sum')
        .modifyStats(ctx => { ctx.stats.attack += ctx.level * 1.5 })
        .onToolDamage(ctx => { ctx.amount = Math.max(0, ctx.amount - ctx.level) })
        .inventoryTick(ctx => {
            if (ctx.selected) {
                ctx.data.putInt('SelectedTicks', ctx.data.getInt('SelectedTicks') + 1)
            }
        })
})

TinkerEvents.modifyTraits(event => {
    event.modify('kubejs:port_edge', trait => {
        trait.appendHandler('modifyStats', ctx => { ctx.stats.miningSpeed += 2 })
    })
})

TinkerEvents.modifyMaterials(event => {
    event.modify('kubejs:port_crystal', material => {
        material.head(700, 7, 6, 3)
    })
    console.info('[NIRVANA-INTEROP] applied TinkerEvents material and trait edits')
})

if (Platform.isLoaded('conarm')) {
    StartupEvents.registry('tconsnirvana:material', event => {
        event.create('example:amethyst').color(0xA77CE3).craftable(true)
            .head(600, 6, 5, 2).handle(1.05, 50).extra(75).item('minecraft:amethyst_shard', 1)
    })
    ArmoryEvents.modifyTraits(event => {
        event.create('example:resolve', trait => {
            trait.maxLevel(2).on('modifyStats', ctx => { ctx.stats.toughness += 1.5 * ctx.level })
        })
    })
    ArmoryEvents.modifyModifiers(event => {
        event.create('example:amethyst_guard', modifier => {
            modifier.maxLevel(3).pointsPerLevel(8).on('incomingDamage', ctx => { ctx.amount *= 0.96 })
        })
    })
    ArmoryEvents.modifyMaterials(event => {
        event.create('example:amethyst', material => {
            material.core(16, 15).plates(1.1, 3, 2).trim(7)
                .trait('core', 'example:resolve', 1)
                .trait('plates', 'example:resolve', 1)
                .trait('trim', 'example:resolve', 1)
        })
        event.modify('wood', material => { material.core(6, 8) })
        console.info('[NIRVANA-INTEROP] registered Armory example:amethyst + resolve + amethyst_guard')
    })
}
