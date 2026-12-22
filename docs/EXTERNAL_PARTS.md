# Register an existing addon part

`AntiqueParts.registerExternal` adds an already registered item to the native stencil table, selected-pattern names, part builder and part chest. Call it during common setup after item registration, consistently on both physical sides. It requires a namespaced ID, positive material-unit cost, stat identifier, item supplier, material predicate, independent-stack factory and localized display-name supplier.

```java
AntiqueParts.registerExternal("example:armor_core", 4, "example:core", MY_PART,
    material -> ArmorRegistry.hasCore(material.identifier),
    material -> MyParts.createCore(material),
    () -> Component.translatable("item.example.armor_core"));
```

The predicate is resolved at processing time, so later material edits can change availability without rebuilding the catalog. The factory must return a stack of the registered item. Its result is defensively copied. Empty results reject processing. Existing items and native tool statistics remain unchanged. The addon supplies its own casts, melting and casting recipes even when it reuses a built-in stat such as `Handle`. A material's `castingFluid` binding only generates recipes for compatible built-in parts.

`Definition.displayName()`, `acceptsMaterial(material)` and `external()` expose the same behavior to callers. The existing four-component `Definition` record constructor and all native part IDs remain compatible. Native color and tooltip handlers leave external items to their owning addon. Patterns retain their normal component encoding, with the namespaced external ID in the `Pattern` field.

The pattern chest recognizes `example:cast_armor_core` and `example:clay_cast_armor_core` when `example:armor_core` is a registered external part. The chest enforces the same duplicate and metal/clay rules as it does for built-in parts. For stone parts that use the native material component, the smeltery recovers 72 mB of seared stone per material unit unless a more specific recipe takes precedence.

The Armory integration verifies all seven external armor parts through the actual native part-builder planner, including unchanged preview inputs, exact costs and retained patterns. Native pickaxe-head processing is also checked.
