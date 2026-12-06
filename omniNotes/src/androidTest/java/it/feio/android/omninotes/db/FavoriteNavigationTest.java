/*
 * Copyright (C) 2013-2026 Federico Iosue (omninotes@iosue.it)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package it.feio.android.omninotes.db;

import static it.feio.android.omninotes.utils.ConstantsBase.PREF_NAVIGATION;
import static org.junit.Assert.assertEquals;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.models.misc.DynamicNavigationLookupTable;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.Navigation;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class FavoriteNavigationTest extends BaseAndroidTestCase {

  @Test
  public void favoritesNavigationReturnsOnlyNonTrashedFavorites() {
    Note favorite = createNote("favorite", 10_000L);
    Note trashedFavorite = createNote("trashed favorite", 20_000L);
    createNote("regular", 30_000L);
    dbHelper.updateNoteFavorite(favorite.get_id(), true);
    dbHelper.updateNoteFavorite(trashedFavorite.get_id(), true);
    dbHelper.trashNote(dbHelper.getNote(trashedFavorite.get_id()), true);
    Prefs.putString(PREF_NAVIGATION, "Favorites");

    assertEquals(Navigation.FAVORITES, Navigation.getNavigation());
    List<Note> notes = dbHelper.getAllNotes(true);

    assertEquals(1, notes.size());
    assertEquals(favorite.get_id(), notes.get(0).get_id());
  }

  @Test
  public void lookupTableCountsOnlyNonTrashedFavorites() {
    Note favorite = createNote("favorite", 40_000L);
    Note trashedFavorite = createNote("trashed favorite", 50_000L);
    createNote("regular", 60_000L);
    dbHelper.updateNoteFavorite(favorite.get_id(), true);
    dbHelper.updateNoteFavorite(trashedFavorite.get_id(), true);
    dbHelper.trashNote(dbHelper.getNote(trashedFavorite.get_id()), true);

    DynamicNavigationLookupTable lookupTable = DynamicNavigationLookupTable.getInstance();
    lookupTable.update();

    assertEquals(1, lookupTable.getFavorites());
  }

  private Note createNote(String title, long creation) {
    Note note = new Note();
    note.setTitle(title);
    note.setContent(title + " content");
    note.setCreation(creation);
    note.setLastModification(creation);
    dbHelper.updateNote(note, false);
    return note;
  }
}