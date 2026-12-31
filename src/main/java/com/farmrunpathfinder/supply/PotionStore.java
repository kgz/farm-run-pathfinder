package com.farmrunpathfinder.supply;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;

/**
 * Bank potion storage: doses live in varps, not in the bank container. Read with the game's own
 * potion-store scripts (same source Quest Helper uses). Widget index and click widgets follow
 * Quest Helper's PotionStorage (BSD-2).
 */
public final class PotionStore
{
	static final int COMPONENTS_PER_POTION = 5;

	private PotionStore()
	{
	}

	static Map<Integer, Integer> read(Client client)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return Collections.emptyMap();
		}
		final EnumComposition potions = client.getEnum(EnumID.POTIONSTORE_POTIONS);
		if (potions == null || potions.getIntVals() == null)
		{
			return Collections.emptyMap();
		}
		final Map<Integer, Integer> counts = new HashMap<>();
		for (int potionEnumId : potions.getIntVals())
		{
			if (potionEnumId <= 0)
			{
				continue;
			}
			final EnumComposition potion = client.getEnum(potionEnumId);
			if (potion == null)
			{
				continue;
			}
			client.runScript(ScriptID.POTIONSTORE_DOSES, potionEnumId);
			if (client.getIntStackSize() <= 0)
			{
				continue;
			}
			addDoses(counts, client.getIntStack()[0], potion::getIntValue);
		}
		return counts;
	}

	/** Turns a dose total into 4-, 3-, 2- and 1-dose potions, largest first. */
	static void addDoses(Map<Integer, Integer> counts, int doses, IntUnaryOperator itemForDose)
	{
		for (int dose = 4; dose >= 1 && doses > 0; dose--)
		{
			final int id = itemForDose.applyAsInt(dose);
			if (id <= 0 || doses < dose)
			{
				continue;
			}
			final int n = doses / dose;
			counts.merge(id, n, Integer::sum);
			doses -= n * dose;
		}
	}

	public static int widgetIndex(Client client, int itemId)
	{
		if (client == null || itemId <= 0)
		{
			return -1;
		}
		if (itemId == ItemID.VIAL_EMPTY)
		{
			return client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS) > 0
				? potionCount(client) * COMPONENTS_PER_POTION + 4
				: -1;
		}
		int potionIdx = 0;
		for (EnumComposition group : groups(client))
		{
			if (group == null || group.getIntVals() == null)
			{
				continue;
			}
			for (int potionEnumId : group.getIntVals())
			{
				if (matches(client, potionEnumId, itemId))
				{
					return potionIdx * COMPONENTS_PER_POTION;
				}
				potionIdx++;
			}
		}
		return -1;
	}

	public static void prepareWidgets(Client client)
	{
		if (client == null)
		{
			return;
		}
		final Widget content = client.getWidget(InterfaceID.Bankmain.POTIONSTORE_ITEMS);
		if (content == null || content.getChildren() != null)
		{
			return;
		}
		int childIdx = 0;
		final int potions = potionCount(client) + 1;
		for (int i = 0; i < potions; i++)
		{
			for (int j = 0; j < COMPONENTS_PER_POTION; j++)
			{
				content.createChild(childIdx++, WidgetType.GRAPHIC);
			}
		}
		content.createChild(childIdx++, WidgetType.GRAPHIC);
		content.createChild(childIdx++, WidgetType.RECTANGLE);
		content.createChild(childIdx++, WidgetType.TEXT);
		content.createChild(childIdx++, WidgetType.RECTANGLE);
		content.createChild(childIdx, WidgetType.TEXT);
	}

	private static boolean matches(Client client, int potionEnumId, int itemId)
	{
		if (potionEnumId <= 0)
		{
			return false;
		}
		final EnumComposition potion = client.getEnum(potionEnumId);
		if (potion == null)
		{
			return false;
		}
		for (int dose = 1; dose <= 4; dose++)
		{
			if (potion.getIntValue(dose) == itemId)
			{
				return true;
			}
		}
		return false;
	}

	private static int potionCount(Client client)
	{
		int count = 0;
		for (EnumComposition group : groups(client))
		{
			if (group != null && group.getIntVals() != null)
			{
				count += group.getIntVals().length;
			}
		}
		return count;
	}

	private static EnumComposition[] groups(Client client)
	{
		return new EnumComposition[]{
			client.getEnum(EnumID.POTIONSTORE_POTIONS),
			client.getEnum(EnumID.POTIONSTORE_UNFINISHED_POTIONS)
		};
	}
}
