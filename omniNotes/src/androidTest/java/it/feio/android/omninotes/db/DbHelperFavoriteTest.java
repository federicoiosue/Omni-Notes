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

import static it.feio.android.omninotes.utils.ConstantsBase.DATABASE_NAME;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_FAVORITES_FIRST;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_NAVIGATION;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_SORTING_COLUMN;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Category;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.testutils.BaseAndroidTestCase;
import it.feio.android.omninotes.utils.ParcelableUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class DbHelperFavoriteTest extends BaseAndroidTestCase {

  @Test
  public void updateNoteFavoritePersistsAndIsTargeted() {
    Note note = createNote("favorite", 10_000L, 10_000L, null);
    long noteId = note.get_id();
    assertFalse(dbHelper.getNote(noteId).isFavorite());

    assertTrue(dbHelper.updateNoteFavorite(noteId, true));

    Note reloaded = dbHelper.getNote(noteId);
    assertTrue(reloaded.isFavorite());
    assertEquals("favorite", reloaded.getTitle());
    assertEquals("favorite content", reloaded.getContent());

    assertTrue(dbHelper.updateNoteFavorite(noteId, false));
    assertFalse(dbHelper.getNote(noteId).isFavorite());

    dbHelper.deleteNote(noteId, false);
    assertFalse(dbHelper.updateNoteFavorite(noteId, true));
  }

  @Test
  public void newFavoriteIsPersistedByFullRowInsert() {
    Note note = new Note();
    note.setTitle("new favorite");
    note.setContent("new favorite content");
    note.setCreation(15_000L);
    note.setLastModification(15_000L);
    note.setFavorite(true);

    dbHelper.updateNote(note, false);

    Note reloaded = dbHelper.getNote(note.get_id());
    assertNotNull(reloaded);
    assertTrue(reloaded.isFavorite());
  }

  @Test
  public void favoritesArePinnedAcrossSortModes() {
    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    long now = System.currentTimeMillis();
    Note favorite = createNote("zzz favorite", now - 4_000, now - 4_000,
        String.valueOf(now + 100_000));
    createNote("aaa regular", now - 3_000, now - 3_000, String.valueOf(now + 1_000));
    createNote("mmm regular", now - 2_000, now - 1_000, null);
    createNote("bbb regular", now - 1_000, now - 5_000, null);
    assertTrue(dbHelper.updateNoteFavorite(favorite.get_id(), true));

    for (String sortColumn : new String[]{DbHelper.KEY_TITLE, DbHelper.KEY_CREATION,
        DbHelper.KEY_LAST_MODIFICATION, DbHelper.KEY_REMINDER}) {
      Prefs.edit().putString(PREF_SORTING_COLUMN, sortColumn).commit();

      List<Note> notes = dbHelper.getNotesActive();

      assertEquals(4, notes.size());
      assertEquals("sort by " + sortColumn, favorite.get_id(), notes.get(0).get_id());
    }
  }

  @Test
  public void favoritesAreNotPinnedWhenPreferenceIsOff() {
    assertFalse(Prefs.getBoolean(PREF_FAVORITES_FIRST, false));
    long now = System.currentTimeMillis();
    Note favorite = createNote("zzz favorite", now - 4_000, now - 4_000,
        String.valueOf(now + 100_000));
    Note firstByTitle = createNote("aaa regular", now - 3_000, now - 3_000,
        String.valueOf(now + 1_000));
    Note lastModified = createNote("mmm regular", now - 2_000, now - 1_000,
        String.valueOf(now + 2_000));
    Note lastCreated = createNote("bbb regular", now - 1_000, now - 5_000,
        String.valueOf(now + 3_000));
    assertTrue(dbHelper.updateNoteFavorite(favorite.get_id(), true));

    assertFirstNoteForSort(DbHelper.KEY_TITLE, firstByTitle);
    assertFirstNoteForSort(DbHelper.KEY_CREATION, lastCreated);
    assertFirstNoteForSort(DbHelper.KEY_LAST_MODIFICATION, lastModified);
    assertFirstNoteForSort(DbHelper.KEY_REMINDER, firstByTitle);
  }

  private void assertFirstNoteForSort(String sortColumn, Note expected) {
    Prefs.edit().putString(PREF_SORTING_COLUMN, sortColumn).commit();

    List<Note> notes = dbHelper.getNotesActive();

    assertEquals(4, notes.size());
    assertEquals("sort by " + sortColumn, expected.get_id(), notes.get(0).get_id());
  }

  @Test
  public void favoritesArePinnedInCategoryAndUncategorizedLists() {
    Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, true).commit();
    Category category = new Category(60_000L, "Category", "", "#000000");
    dbHelper.updateCategory(category);
    Note categoryFavorite = createNote("zzz category favorite", 61_000L, 61_000L, null);
    categoryFavorite.setCategory(category);
    dbHelper.updateNote(categoryFavorite, false);
    Note categoryRegular = createNote("aaa category regular", 62_000L, 62_000L, null);
    categoryRegular.setCategory(category);
    dbHelper.updateNote(categoryRegular, false);
    assertTrue(dbHelper.updateNoteFavorite(categoryFavorite.get_id(), true));

    Note uncategorizedFavorite = createNote("zzz uncategorized favorite", 63_000L, 63_000L, null);
    createNote("aaa uncategorized regular", 64_000L, 64_000L, null);
    assertTrue(dbHelper.updateNoteFavorite(uncategorizedFavorite.get_id(), true));

    assertEquals(categoryFavorite.get_id(),
        dbHelper.getNotesByCategory(category.getId()).get(0).get_id());
    assertEquals(uncategorizedFavorite.get_id(),
        dbHelper.getNotesUncategorized().get(0).get_id());
  }

  @Test
  public void favoritesDoNotReorderArchiveTrashSearchAndReminders() {
    long now = System.currentTimeMillis();
    Note archivedFavorite = createNote("zzz archived favorite", now - 6_000, now - 6_000, null);
    Note archivedRegular = createNote("aaa archived regular", now - 5_000, now - 5_000, null);
    assertTrue(dbHelper.updateNoteFavorite(archivedFavorite.get_id(), true));
    dbHelper.archiveNote(archivedFavorite, true);
    dbHelper.archiveNote(archivedRegular, true);

    Note trashedFavorite = createNote("zzz trashed favorite", now - 4_000, now - 4_000, null);
    Note trashedRegular = createNote("aaa trashed regular", now - 3_000, now - 3_000, null);
    assertTrue(dbHelper.updateNoteFavorite(trashedFavorite.get_id(), true));
    dbHelper.trashNote(dbHelper.getNote(trashedFavorite.get_id()), true);
    dbHelper.trashNote(trashedRegular, true);

    Note searchFavorite = createNote("zzz search favorite", now - 2_000, now - 2_000, null);
    createNote("aaa search regular", now - 1_000, now - 1_000, null);
    assertTrue(dbHelper.updateNoteFavorite(searchFavorite.get_id(), true));

    Note reminderFavorite = createNote("zzz reminder favorite", now, now,
        String.valueOf(now + 100_000));
    Note reminderRegular = createNote("aaa reminder regular", now + 1_000, now + 1_000,
        String.valueOf(now + 1_000));
    assertTrue(dbHelper.updateNoteFavorite(reminderFavorite.get_id(), true));

    for (boolean favoritesFirst : new boolean[]{false, true}) {
      Prefs.edit().putBoolean(PREF_FAVORITES_FIRST, favoritesFirst).commit();
      Prefs.putString(PREF_NAVIGATION, "Notes");

      assertEquals(archivedRegular.get_id(), dbHelper.getNotesArchived().get(0).get_id());
      assertEquals(trashedRegular.get_id(), dbHelper.getNotesTrashed().get(0).get_id());
      assertEquals("aaa search regular", dbHelper.getNotesByPattern("search").get(0).getTitle());

      Prefs.putString(PREF_NAVIGATION, "Reminders");
      assertEquals(reminderRegular.get_id(),
          dbHelper.getNotesWithReminder(false).get(0).get_id());
    }
  }

  @Test
  public void favoritesNavigationSearchReturnsOnlyFavoritesWithLegacyOrdering() {
    Note favorite = createNote("zzz match favorite", 70_000L, 70_000L, null);
    createNote("aaa match regular", 71_000L, 71_000L, null);
    assertTrue(dbHelper.updateNoteFavorite(favorite.get_id(), true));

    Prefs.putString(PREF_NAVIGATION, "Favorites");
    List<Note> favorites = dbHelper.getNotesByPattern("match");
    assertEquals(1, favorites.size());
    assertEquals(favorite.get_id(), favorites.get(0).get_id());

    Prefs.putString(PREF_NAVIGATION, "Notes");
    List<Note> allNotes = dbHelper.getNotesByPattern("match");
    assertEquals(2, allNotes.size());
    assertEquals("aaa match regular", allNotes.get(0).getTitle());
  }

  @Test
  public void updateNoteMergedPreservesExternallyChangedFavorite() {
    Note note = createNote("merge", 20_000L, 20_000L, null);
    Note original = dbHelper.getNote(note.get_id());
    Note editor = new Note(original);
    editor.setTitle("edited title");

    assertTrue(dbHelper.updateNoteFavorite(note.get_id(), true));
    assertTrue(dbHelper.getNote(note.get_id()).isFavorite());

    Note saved = dbHelper.updateNoteMerged(editor, original, false);

    assertNotNull(saved);
    assertEquals("edited title", saved.getTitle());
    assertTrue(saved.isFavorite());
    assertTrue(dbHelper.getNote(note.get_id()).isFavorite());
  }

  @Test
  public void trashedNoteRejectsFavoriteUpdate() {
    Note note = createNote("trashed", 30_000L, 30_000L, null);
    assertTrue(dbHelper.updateNoteFavorite(note.get_id(), true));
    Note favorite = dbHelper.getNote(note.get_id());
    assertTrue(favorite.isFavorite());

    dbHelper.trashNote(favorite, true);

    Note trashed = dbHelper.getNote(note.get_id());
    assertTrue(trashed.isTrashed());
    assertTrue(trashed.isFavorite());
    assertFalse(dbHelper.updateNoteFavorite(note.get_id(), false));
    assertTrue(dbHelper.getNote(note.get_id()).isFavorite());
  }

  @Test
  public void favoriteQueryAndCountIgnoreTrashedNotes() {
    Note favorite = createNote("favorite", 40_000L, 40_000L, null);
    Note trashedFavorite = createNote("trashed favorite", 41_000L, 41_000L, null);
    createNote("regular", 42_000L, 42_000L, null);
    assertTrue(dbHelper.updateNoteFavorite(favorite.get_id(), true));
    assertTrue(dbHelper.updateNoteFavorite(trashedFavorite.get_id(), true));
    dbHelper.trashNote(dbHelper.getNote(trashedFavorite.get_id()), true);

    assertTrue(dbHelper.getNote(trashedFavorite.get_id()).isFavorite());
    assertEquals(1, dbHelper.getFavoriteNotesCount());
    List<Note> favorites = dbHelper.getFavoriteNotes();
    assertEquals(1, favorites.size());
    assertEquals(favorite.get_id(), favorites.get(0).get_id());
  }

  @Test
  public void parcelRoundTripPreservesFavorite() {
    Note note = new Note();
    note.setCreation(50_000L);
    note.setTitle("parcel");
    note.setFavorite(true);
    note.setAttachmentsList(new ArrayList<>(
        Collections.singletonList(new Attachment(Uri.EMPTY, ""))));

    Note restored = ParcelableUtil.unmarshall(ParcelableUtil.marshall(note), Note.CREATOR);

    assertTrue(restored.isFavorite());
  }

  @Test
  public void upgradeScriptAddsFavoriteColumnWithZeroDefault() throws Exception {
    try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
      db.execSQL("CREATE TABLE notes (creation INTEGER PRIMARY KEY, title TEXT)");
      db.execSQL("INSERT INTO notes (creation, title) VALUES (1, 'existing')");

      for (String statement : SqlParser.parseSqlFile("sql/upgrade-660.sql",
          testContext.getAssets())) {
        db.execSQL(statement);
      }

      try (Cursor cursor = db.rawQuery("SELECT favorite FROM notes WHERE creation = 1", null)) {
        assertTrue(cursor.moveToFirst());
        assertEquals(0, cursor.getInt(0));
      }
    }
  }

  @Test
  public void upgradeFrom501To660RunsSqlBeforeUpgradeProcessors() {
    dbHelper.getDatabase(true).close();
    testContext.deleteDatabase(DATABASE_NAME);

    LegacyDbHelper legacyDbHelper = new LegacyDbHelper(testContext);
    legacyDbHelper.getWritableDatabase();
    legacyDbHelper.close();

    dbHelper = DbHelper.getInstance(true);
    SQLiteDatabase upgradedDb = dbHelper.getDatabase(true);

    assertTrue(hasColumn(upgradedDb, DbHelper.KEY_FAVORITE));
    Note upgradedNote = dbHelper.getNote(1L);
    assertNotNull(upgradedNote);
    assertEquals("legacy note", upgradedNote.getTitle());
    assertFalse(upgradedNote.isFavorite());
  }

  private boolean hasColumn(SQLiteDatabase db, String columnName) {
    try (Cursor cursor = db.rawQuery("PRAGMA table_info(" + DbHelper.TABLE_NOTES + ")", null)) {
      int nameIndex = cursor.getColumnIndex("name");
      while (cursor.moveToNext()) {
        if (columnName.equals(cursor.getString(nameIndex))) {
          return true;
        }
      }
    }
    return false;
  }

  private static class LegacyDbHelper extends SQLiteOpenHelper {

    LegacyDbHelper(Context context) {
      super(context, DATABASE_NAME, null, 501);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
      db.execSQL("CREATE TABLE notes ("
          + "creation INTEGER PRIMARY KEY, "
          + "last_modification INTEGER, "
          + "title TEXT, "
          + "content TEXT, "
          + "archived INTEGER, "
          + "trashed INTEGER, "
          + "alarm INTEGER DEFAULT null, "
          + "reminder_fired INTEGER, "
          + "recurrence_rule TEXT, "
          + "latitude REAL, "
          + "longitude REAL, "
          + "address TEXT, "
          + "category_id INTEGER DEFAULT null, "
          + "locked INTEGER, "
          + "checklist INTEGER)");
      db.execSQL("CREATE TABLE attachments ("
          + "attachment_id INTEGER PRIMARY KEY AUTOINCREMENT, "
          + "uri TEXT, "
          + "name TEXT, "
          + "size INTEGER, "
          + "length INTEGER, "
          + "mime_type TEXT, "
          + "note_id INTEGER)");
      db.execSQL("CREATE TABLE categories ("
          + "category_id INTEGER PRIMARY KEY, "
          + "name TEXT, "
          + "description TEXT, "
          + "color TEXT)");
      db.execSQL("INSERT INTO notes (creation, last_modification, title, content) "
          + "VALUES (1, 1, 'legacy note', 'legacy content')");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }
  }

  private Note createNote(String title, long creation, long lastModification, String alarm) {
    Note note = new Note();
    note.setTitle(title);
    note.setContent(title + " content");
    note.setCreation(creation);
    note.setLastModification(lastModification);
    note.setAlarm(alarm);
    dbHelper.updateNote(note, false);
    return note;
  }
}