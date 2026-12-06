# SNN reaction types

This document describes the concrete reaction types accepted by the
`reaction_type` property in the `reactions` section. The general configuration
structure is documented in [`SNN_CONFIGURATION.md`](SNN_CONFIGURATION.md).

## Table of contents

- [`DOPAMINE_ON_EAT`](#dopamine_on_eat)
- [`DOPAMINE_ON_ENTER`](#dopamine_on_enter)

## `DOPAMINE_ON_EAT`

Releases a fixed amount of dopamine every time the agent eats an object of one
kind. Food eaten inside a container counts as food.

```yaml
- name: FoodReward
  reaction_type: DOPAMINE_ON_EAT
  params:
    object: food
    amount: 5.0
```

Parameters:

- `object` - kind of eaten object: `food` or `poison`; required.
- `amount` - released dopamine; required.

## `DOPAMINE_ON_ENTER`

Releases a fixed amount of dopamine every time the agent enters an object of one
kind.

```yaml
- name: ContainerCue
  reaction_type: DOPAMINE_ON_ENTER
  params:
    object: container
    amount: 1.0
```

Parameters:

- `object` - kind of entered object: `container`; required.
- `amount` - released dopamine; required.
