package com.farmrunpathfinder.supply;

import static org.junit.Assert.assertEquals;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class PotionStoreTest
{
	@Test
	public void dosesBecomeLargestPotionsFirst()
	{
		final Map<Integer, Integer> counts = new HashMap<>();
		PotionStore.addDoses(counts, 6, dose ->
		{
			switch (dose)
			{
				case 4:
					return ItemID._4DOSE2COMBAT;
				case 3:
					return ItemID._3DOSE2COMBAT;
				case 2:
					return ItemID._2DOSE2COMBAT;
				case 1:
					return ItemID._1DOSE2COMBAT;
				default:
					return 0;
			}
		});
		assertEquals(Integer.valueOf(1), counts.get(ItemID._4DOSE2COMBAT));
		assertEquals(Integer.valueOf(1), counts.get(ItemID._2DOSE2COMBAT));
		assertEquals(2, counts.size());
	}

	@Test
	public void widgetIndexNeedsAClientAndItem()
	{
		assertEquals(-1, PotionStore.widgetIndex(null, ItemID._4DOSEDIVINECOMBAT));
		assertEquals(-1, PotionStore.widgetIndex(null, ItemID.VIAL_EMPTY));
		assertEquals(-1, PotionStore.widgetIndex(null, 0));
		assertEquals(-1, PotionStore.widgetIndex(null, -1));
	}

	@Test
	public void prepareWidgetsIgnoresAMissingClient()
	{
		PotionStore.prepareWidgets(null);
	}
}
