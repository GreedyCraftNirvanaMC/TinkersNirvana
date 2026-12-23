function checkNirvana(condition, label) {
    if (!condition) {
        throw new Error('[NIRVANA-INTEROP] FAIL ' + label)
    }
    console.info('[NIRVANA-INTEROP] PASS ' + label)
}

ServerEvents.recipes(event => {
    event.custom({
        type: 'tconsnirvana:drying',
        ingredient: { item: 'minecraft:echo_shard' },
        result: { id: 'minecraft:amethyst_shard', count: 2 },
        time: 37
    }).id('kubejs:nirvana_interop_drying')
    if (Platform.isLoaded('conarm')) {
        event.custom({
            type: 'conarm:armor_modifier',
            modifier: 'example:amethyst_guard',
            points: 2,
            ingredients: [{ ingredient: { item: 'minecraft:amethyst_shard' }, count: 1 }]
        }).id('example:armory/amethyst_guard')
    }
})

ServerEvents.afterRecipes(event => {
    checkNirvana(event.countRecipes({id: 'kubejs:nirvana_interop_drying'}) == 1, 'one native drying recipe after recipe load')
    if (Platform.isLoaded('conarm')) {
        checkNirvana(event.countRecipes({id: 'example:armory/amethyst_guard'}) == 1, 'one native Armory modifier recipe')
    }
})

// 每次重新加载服务端脚本后，在首个逻辑服务端刻验证绑定，所有升级只在临时工具上执行。
let nirvanaChecked = false
ServerEvents.tick(event => {
    if (nirvanaChecked) return
    nirvanaChecked = true
    const Materials = Java.loadClass('com.gctn.tconstruct.library.TinkerMaterials')
    const Pickaxe = Java.loadClass('com.gctn.tconstruct.tools.tools.Pickaxe')
    const ToolBuilder = Java.loadClass('com.gctn.tconstruct.tools.ToolBuilder')
    const crystal = Materials.getMaterial('kubejs:port_crystal')
    checkNirvana(crystal != null && crystal.isCastable(), 'castable material installed')
    const tool = Pickaxe.initPickaxe(crystal, crystal, crystal)
    const stats = ToolBuilder.savedStats(tool)
    checkNirvana(stats.getFloat('Attack') == 10.5 && stats.getFloat('MiningSpeed') == 9, 'assembled pickaxe attack 10.5 and speed 9')
    const before = TinkerToolUpgrades.getAvailableSlots(tool)
    checkNirvana(TinkerToolUpgrades.isSupported(tool) && TinkerToolUpgrades.getLevel(tool) == 0, 'tool starts at level zero')
    checkNirvana(TinkerToolUpgrades.tryUpgrade(tool) && TinkerToolUpgrades.getLevel(tool) == 1 &&
        TinkerToolUpgrades.getAvailableSlots(tool) == before + 1, 'level and free slots both increase by one')
    checkNirvana(!TinkerToolUpgrades.tryUpgrade(Item.of('minecraft:iron_pickaxe')), 'unsupported item rejected')
    const ingot = Item.of('minecraft:iron_ingot')
    const melted = TinkerSmeltery.meltingOutput(ingot)
    checkNirvana(melted.getAmount() == 144, 'iron yields 144 mB')
    const recast = TinkerSmeltery.castingOutput(false, Item.of('tconsnirvana:cast_ingot'), melted)
    checkNirvana(recast.id == 'minecraft:iron_ingot' && melted.getAmount() == 144, 'non-consuming iron casting preview')
    const headCast = Item.of('tconsnirvana:cast_pickaxe_head')
    const head = TinkerSmeltery.castingOutput(false, headCast, Fluid.of('tconsnirvana:venom', 288))
    checkNirvana(head.id == 'tconsnirvana:parts/pickaxe_head' && TinkerSmeltery.meltingOutput(head).getAmount() == 288,
        'startup casting binding round trip 288 mB')
    checkNirvana(TinkerSmeltery.castingOutput(false, headCast, Fluid.of('tconsnirvana:venom', 287)).isEmpty(),
        'underfilled cast rejected')
    let armor = null
    if (Platform.isLoaded('conarm')) {
        const ArmorData = Java.loadClass('com.gctn.tinkersarmorynirvana.armor.ArmorData')
        const ArmoryContent = Java.loadClass('com.gctn.tinkersarmorynirvana.ArmoryContent')
        const Workshop = Java.loadClass('com.gctn.tinkersarmorynirvana.station.ArmoryWorkshop')
        const amethyst = 'example:amethyst'
        armor = ArmorData.create(ArmoryContent.ARMORS.get('helmet').get(), amethyst, amethyst, amethyst)
        checkNirvana(ArmorData.stats(armor).toughness == 3.5, 'armor trait gives 3.5 toughness')
        const modified = Workshop.applyModifier(armor, 'example:amethyst_guard', 2)
        checkNirvana(!modified.isEmpty() && Math.abs(ArmorData.transform(modified, null, 'incomingDamage', null, 100) - 96) < 0.001,
            'armor modifier transforms 100 damage to 96')
    }
    if (Platform.isLoaded('tinkerstoolupgrade')) {
        const Progression = Java.loadClass('com.gctn.tinkerstoolupgrade.Progression')
        checkNirvana(Progression.supported(tool) && Progression.level(tool) == 1 && Progression.experience(tool) == 0,
            'ToolUpgrade Java progression shares the level and keeps XP independent')
        if (armor != null) {
            checkNirvana(Progression.isArmor(armor) && Progression.supported(armor), 'ToolUpgrade recognizes scripted armor')
        }
    }
    console.info('[NIRVANA-INTEROP] COMPLETE conarm=' + Platform.isLoaded('conarm') + ' upgrade=' + Platform.isLoaded('tinkerstoolupgrade'))
})
