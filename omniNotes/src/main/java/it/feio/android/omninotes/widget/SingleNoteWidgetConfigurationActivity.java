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

package it.feio.android.omninotes.widget;

import static it.feio.android.omninotes.utils.ConstantsBase.PREF_WIDGET_NOTE_PREFIX;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.Navigation;
import it.feio.android.omninotes.utils.TextHelper;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SingleNoteWidgetConfigurationActivity extends Activity {

  private static final String STATE_SELECTED_NOTE_ID = "selected_note_id";

  private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
  private Long selectedNoteId;
  private Button confirmButton;
  private NotesAdapter adapter;
  private ListView listView;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setResult(RESULT_CANCELED);
    setContentView(R.layout.activity_single_note_widget_configuration);

    appWidgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID);
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      finish();
      return;
    }

    adapter = new NotesAdapter(this);
    listView = findViewById(R.id.single_note_widget_list);
    listView.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
    listView.setDrawSelectorOnTop(true);
    listView.setAdapter(adapter);
    listView.setOnItemClickListener((parent, view, position, id) -> {
      Note note = adapter.getItem(position);
      selectedNoteId = note != null ? note.get_id() : null;
      adapter.setSelectedNoteId(selectedNoteId);
      listView.setItemChecked(position, true);
      updateConfirmButton();
    });

    confirmButton = findViewById(R.id.single_note_widget_confirm);
    confirmButton.setOnClickListener(v -> confirmSelection());

    if (savedInstanceState != null) {
      long restoredNoteId = savedInstanceState.getLong(STATE_SELECTED_NOTE_ID, -1L);
      if (restoredNoteId != -1L) {
        selectedNoteId = restoredNoteId;
        adapter.setSelectedNoteId(selectedNoteId);
      }
    }
    updateConfirmButton();

    EditText search = findViewById(R.id.single_note_widget_search);
    search.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }

      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
      }

      @Override
      public void afterTextChanged(Editable s) {
        adapter.filter(s != null ? s.toString() : "");
        syncSelection();
      }
    });

    new LoadNotesTask(this).executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
  }

  @Override
  protected void onSaveInstanceState(Bundle outState) {
    if (selectedNoteId != null) {
      outState.putLong(STATE_SELECTED_NOTE_ID, selectedNoteId);
    }
    super.onSaveInstanceState(outState);
  }

  private void syncSelection() {
    if (selectedNoteId != null && adapter.isLoaded() && !adapter.contains(selectedNoteId)) {
      selectedNoteId = null;
      adapter.setSelectedNoteId(null);
    }
    int position = selectedNoteId != null ? adapter.getPosition(selectedNoteId) : -1;
    if (position >= 0) {
      listView.setItemChecked(position, true);
    } else {
      listView.clearChoices();
    }
    updateConfirmButton();
  }

  private void updateConfirmButton() {
    confirmButton.setEnabled(selectedNoteId != null);
  }

  private void confirmSelection() {
    if (selectedNoteId == null) {
      return;
    }

    Note currentNote = DbHelper.getInstance().getNote(selectedNoteId);
    if (currentNote == null || Boolean.TRUE.equals(currentNote.isTrashed())) {
      rejectSelection(R.string.widget_single_note_unavailable);
      return;
    }
    if (Boolean.TRUE.equals(currentNote.isLocked())) {
      rejectSelection(R.string.widget_single_note_locked);
      return;
    }

    Prefs.edit().putString(PREF_WIDGET_NOTE_PREFIX + appWidgetId,
        String.valueOf(selectedNoteId)).apply();
    SingleNoteWidgetProvider
        .updateAppWidget(this, AppWidgetManager.getInstance(this), appWidgetId);

    Intent resultValue = new Intent();
    resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
    setResult(RESULT_OK, resultValue);
    finish();
  }

  private void rejectSelection(int messageRes) {
    Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show();
    setResult(RESULT_CANCELED);
    finish();
  }

  private static class SearchableNote {

    private final Note note;
    private final String searchText;

    SearchableNote(Note note) {
      this.note = note;
      this.searchText = (safe(note.getTitle()) + "\n" + safe(note.getContent()))
          .toLowerCase(Locale.ROOT);
    }
  }

  private static class LoadNotesTask extends AsyncTask<Void, Void, List<SearchableNote>> {

    private final WeakReference<SingleNoteWidgetConfigurationActivity> activityReference;

    LoadNotesTask(SingleNoteWidgetConfigurationActivity activity) {
      this.activityReference = new WeakReference<>(activity);
    }

    @Override
    protected List<SearchableNote> doInBackground(Void... voids) {
      String where = " WHERE " + DbHelper.KEY_ARCHIVED + " IS NOT 1 AND "
          + DbHelper.KEY_TRASHED + " IS NOT 1 AND " + DbHelper.KEY_LOCKED + " IS NOT 1 ";
      List<Note> notes = DbHelper.getInstance().getNotes(where, true);
      List<SearchableNote> searchableNotes = new ArrayList<>(notes.size());
      for (Note note : notes) {
        searchableNotes.add(new SearchableNote(note));
      }
      return searchableNotes;
    }

    @Override
    protected void onPostExecute(List<SearchableNote> notes) {
      SingleNoteWidgetConfigurationActivity activity = activityReference.get();
      if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
        activity.adapter.setNotes(notes);
        activity.syncSelection();
      }
    }
  }

  private static class NotesAdapter extends BaseAdapter {

    private final LayoutInflater inflater;
    private final Context context;
    private final List<SearchableNote> allNotes = new ArrayList<>();
    private final List<SearchableNote> visibleNotes = new ArrayList<>();
    private String query = "";
    private Long selectedNoteId;
    private boolean loaded;

    NotesAdapter(Context context) {
      this.context = context;
      this.inflater = LayoutInflater.from(context);
    }

    void setNotes(List<SearchableNote> notes) {
      allNotes.clear();
      allNotes.addAll(notes);
      loaded = true;
      filter(query);
    }

    void filter(String query) {
      this.query = query != null ? query : "";
      visibleNotes.clear();
      String normalizedQuery = this.query.trim().toLowerCase(Locale.ROOT);
      if (normalizedQuery.isEmpty()) {
        visibleNotes.addAll(allNotes);
      } else {
        for (SearchableNote note : allNotes) {
          if (note.searchText.contains(normalizedQuery)) {
            visibleNotes.add(note);
          }
        }
      }
      notifyDataSetChanged();
    }

    void setSelectedNoteId(Long selectedNoteId) {
      this.selectedNoteId = selectedNoteId;
      notifyDataSetChanged();
    }

    int getPosition(Long noteId) {
      for (int i = 0; i < visibleNotes.size(); i++) {
        if (noteId.equals(visibleNotes.get(i).note.get_id())) {
          return i;
        }
      }
      return -1;
    }

    boolean contains(Long noteId) {
      for (SearchableNote searchableNote : allNotes) {
        if (noteId.equals(searchableNote.note.get_id())) {
          return true;
        }
      }
      return false;
    }

    boolean isLoaded() {
      return loaded;
    }

    @Override
    public int getCount() {
      return visibleNotes.size();
    }

    @Override
    public Note getItem(int position) {
      return visibleNotes.get(position).note;
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      View view = convertView != null ? convertView
          : inflater.inflate(R.layout.note_layout_widget, parent, false);
      Note note = getItem(position);

      view.setBackgroundResource(R.drawable.note_selector_activated);
      view.setActivated(selectedNoteId != null && selectedNoteId.equals(note.get_id()));

      ((TextView) view.findViewById(R.id.note_title)).setText(safe(note.getTitle()));
      ((TextView) view.findViewById(R.id.note_content)).setText(safe(note.getContent()));
      TextView date = view.findViewById(R.id.note_date);
      if (note.getLastModification() != null) {
        date.setText(TextHelper.getDateText(context, note, Navigation.getNavigation()));
      } else {
        date.setText("");
      }
      ImageView thumbnail = view.findViewById(R.id.attachmentThumbnail);
      thumbnail.setVisibility(View.GONE);
      return view;
    }
  }

  private static String safe(String value) {
    return value != null ? value : "";
  }

}