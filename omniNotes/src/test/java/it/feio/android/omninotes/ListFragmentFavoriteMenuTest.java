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

package it.feio.android.omninotes;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.view.Menu;
import android.view.MenuItem;
import androidx.appcompat.view.ActionMode;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.Navigation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class ListFragmentFavoriteMenuTest {

  @Test
  public void noFavoriteSelectedShowsOnlyAddFavorite() throws Exception {
    var fixture = new Fixture(note(1L, false), note(2L, false));

    fixture.prepareActionModeMenu();

    assertVisible(fixture.favoriteItem, true);
    assertVisible(fixture.unfavoriteItem, false);
  }

  @Test
  public void allFavoritesSelectedShowOnlyRemoveFavorite() throws Exception {
    var fixture = new Fixture(note(1L, true), note(2L, true));

    fixture.prepareActionModeMenu();

    assertVisible(fixture.favoriteItem, false);
    assertVisible(fixture.unfavoriteItem, true);
  }

  @Test
  public void mixedFavoritesSelectionShowsBothActions() throws Exception {
    var fixture = new Fixture(note(1L, false), note(2L, true));

    fixture.prepareActionModeMenu();

    assertVisible(fixture.favoriteItem, true);
    assertVisible(fixture.unfavoriteItem, true);
  }

  private static void assertVisible(MenuItem item, boolean visible) {
    var captor = ArgumentCaptor.forClass(Boolean.class);
    verify(item, atLeastOnce()).setVisible(captor.capture());
    assertEquals(visible, captor.getValue());
  }

  private static Note note(long id, boolean favorite) {
    var note = new Note();
    note.set_id(id);
    note.setFavorite(favorite);
    return note;
  }

  private static final class Fixture {

    private final ListFragment fragment = new ListFragment();
    private final Map<Integer, MenuItem> menuItems = new HashMap<>();
    private final MenuItem favoriteItem = mock(MenuItem.class);
    private final MenuItem unfavoriteItem = mock(MenuItem.class);

    private Fixture(Note... selectedNotes) throws Exception {
      var actionMode = mock(ActionMode.class);
      var menu = mock(Menu.class);
      when(actionMode.getMenu()).thenReturn(menu);
      when(menu.findItem(anyInt())).thenAnswer(invocation -> {
        int id = invocation.getArgument(0);
        if (id == R.id.menu_favorite) {
          return favoriteItem;
        }
        if (id == R.id.menu_unfavorite) {
          return unfavoriteItem;
        }
        return menuItems.computeIfAbsent(id, key -> mock(MenuItem.class));
      });

      Field actionModeField = ListFragment.class.getDeclaredField("actionMode");
      actionModeField.setAccessible(true);
      actionModeField.set(fragment, actionMode);
      selectedNotes(fragment).addAll(List.of(selectedNotes));
    }

    private void prepareActionModeMenu() throws Exception {
      try (var navigation = mockStatic(Navigation.class)) {
        navigation.when(Navigation::getNavigation).thenReturn(Navigation.NOTES);
        Method method = ListFragment.class.getDeclaredMethod("prepareActionModeMenu");
        method.setAccessible(true);
        method.invoke(fragment);
      }
    }

    @SuppressWarnings("unchecked")
    private static List<Note> selectedNotes(ListFragment fragment) throws Exception {
      Method method = ListFragment.class.getDeclaredMethod("getSelectedNotes");
      method.setAccessible(true);
      return (List<Note>) method.invoke(fragment);
    }
  }
}