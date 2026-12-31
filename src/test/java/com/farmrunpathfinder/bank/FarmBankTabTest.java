package com.farmrunpathfinder.bank;

import static org.junit.Assert.assertEquals;
import com.farmrunpathfinder.supply.Holdings;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class FarmBankTabTest
{
	@Test
	public void storedPotionShowsWhenTheBankIsEmpty()
	{
		assertEquals(3, FarmBankTab.shownQty(0, 3));
	}

	@Test
	public void bankCountWinsOverPotionStorage()
	{
		assertEquals(2, FarmBankTab.shownQty(2, 5));
	}

	@Test
	public void missingWhenNeitherBankNorStorageHasIt()
	{
		assertEquals(0, FarmBankTab.shownQty(0, 0));
	}

	@Test
	public void storedCountReadsPotionStorage()
	{
		final Map<Integer, Integer> stored = new HashMap<>();
		stored.put(ItemID._4DOSEDIVINECOMBAT, 2);
		final Map<Holdings.Source, Map<Integer, Integer>> items = new EnumMap<>(Holdings.Source.class);
		items.put(Holdings.Source.POTION_STORAGE, stored);
		final Holdings held = new Holdings(items, Collections.emptyMap(), Collections.emptySet(), true, false);
		assertEquals(2, FarmBankTab.storedCount(held, ItemID._4DOSEDIVINECOMBAT));
		assertEquals(0, FarmBankTab.storedCount(held, ItemID._4DOSE2COMBAT));
		assertEquals(0, FarmBankTab.storedCount(Holdings.EMPTY, ItemID._4DOSEDIVINECOMBAT));
		assertEquals(0, FarmBankTab.storedCount(null, ItemID._4DOSEDIVINECOMBAT));
	}

	@Test
	public void displayUsesTheStoredDoseWhenTheBankHasNone()
	{
		final int[] ids = {
			ItemID._4DOSEDIVINECOMBAT, ItemID._3DOSEDIVINECOMBAT, ItemID._2DOSEDIVINECOMBAT, ItemID._1DOSEDIVINECOMBAT
		};
		assertEquals(ItemID._3DOSEDIVINECOMBAT, FarmBankTab.displayItem(ids, id -> 0,
			id -> id == ItemID._3DOSEDIVINECOMBAT ? 1 : 0));
	}

	@Test
	public void displayPrefersABankedDoseOverAStoredOne()
	{
		final int[] ids = {
			ItemID._4DOSEDIVINECOMBAT, ItemID._3DOSEDIVINECOMBAT, ItemID._2DOSEDIVINECOMBAT, ItemID._1DOSEDIVINECOMBAT
		};
		assertEquals(ItemID._3DOSEDIVINECOMBAT, FarmBankTab.displayItem(ids,
			id -> id == ItemID._3DOSEDIVINECOMBAT ? 1 : 0,
			id -> id == ItemID._4DOSEDIVINECOMBAT ? 4 : 0));
	}

	@Test
	public void displayFallsBackToTheFirstIdWhenNoneAreHeld()
	{
		final int[] ids = {ItemID._4DOSEDIVINECOMBAT, ItemID._3DOSEDIVINECOMBAT};
		assertEquals(ItemID._4DOSEDIVINECOMBAT, FarmBankTab.displayItem(ids, id -> 0, id -> 0));
	}
}
