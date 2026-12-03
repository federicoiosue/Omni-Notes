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

package it.feio.android.omninotes.utils;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.os.Build.VERSION_CODES;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.BuildHelper;
import it.feio.android.omninotes.models.Note;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

public class ShortcutHelperEnableTest {

  private Context context;
  private ShortcutManager shortcutManager;
  private DbHelper dbHelper;
  private Note note;

  @Before
  public void setUp() {
    context = mock(Context.class);
    shortcutManager = mock(ShortcutManager.class);
    dbHelper = mock(DbHelper.class);
    note = new Note();
    note.set_id(42L);
  }

  @Test
  public void enablesExistingPinnedShortcutOnOreoAndAbove() {
    var pinnedShortcut = mock(ShortcutInfo.class);
    when(pinnedShortcut.getId()).thenReturn("42");
    when(context.getSystemService(ShortcutManager.class)).thenReturn(shortcutManager);
    when(shortcutManager.getPinnedShortcuts()).thenReturn(List.of(pinnedShortcut));
    when(dbHelper.getNote(42L)).thenReturn(note);

    try (var buildHelper = mockStatic(BuildHelper.class);
        var db = mockStatic(DbHelper.class)) {
      db.when(DbHelper::getInstance).thenReturn(dbHelper);
      buildHelper.when(() -> BuildHelper.isBelow(VERSION_CODES.O)).thenReturn(false);

      ShortcutHelper.enableShortcut(context, note);
    }

    verify(shortcutManager).enableShortcuts(List.of("42"));
  }

  @Test
  public void doesNotEnableShortcutOfAnotherNote() {
    var pinnedShortcut = mock(ShortcutInfo.class);
    when(pinnedShortcut.getId()).thenReturn("7");
    when(context.getSystemService(ShortcutManager.class)).thenReturn(shortcutManager);
    when(shortcutManager.getPinnedShortcuts()).thenReturn(List.of(pinnedShortcut));
    when(dbHelper.getNote(42L)).thenReturn(note);

    try (var buildHelper = mockStatic(BuildHelper.class);
        var db = mockStatic(DbHelper.class)) {
      db.when(DbHelper::getInstance).thenReturn(dbHelper);
      buildHelper.when(() -> BuildHelper.isBelow(VERSION_CODES.O)).thenReturn(false);

      ShortcutHelper.enableShortcut(context, note);
    }

    verify(shortcutManager, never()).enableShortcuts(anyList());
  }

  @Test
  public void doesNotEnableShortcutOfPermanentlyDeletedNote() {
    when(dbHelper.getNote(42L)).thenReturn(null);

    try (var buildHelper = mockStatic(BuildHelper.class);
        var db = mockStatic(DbHelper.class)) {
      db.when(DbHelper::getInstance).thenReturn(dbHelper);
      buildHelper.when(() -> BuildHelper.isBelow(VERSION_CODES.O)).thenReturn(false);

      ShortcutHelper.enableShortcut(context, note);
    }

    verifyNoInteractions(context, shortcutManager);
  }

  @Test
  public void doesNothingBelowOreo() {
    try (var buildHelper = mockStatic(BuildHelper.class);
        var db = mockStatic(DbHelper.class)) {
      buildHelper.when(() -> BuildHelper.isBelow(VERSION_CODES.O)).thenReturn(true);

      ShortcutHelper.enableShortcut(context, note);

      db.verifyNoInteractions();
    }

    verifyNoInteractions(context, shortcutManager, dbHelper);
  }
}