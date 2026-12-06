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
package it.feio.android.omninotes.async.notes;

import de.greenrobot.event.EventBus;
import it.feio.android.omninotes.async.bus.NotesUpdatedEvent;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import java.util.List;


public class NoteProcessorFavorite extends NoteProcessor {

  boolean favorite;


  public NoteProcessorFavorite(List<Note> notes, boolean favorite) {
    super(notes);
    this.favorite = favorite;
  }


  @Override
  protected void processNote(Note note) {
    if (DbHelper.getInstance().updateNoteFavorite(note.get_id(), favorite)) {
      note.setFavorite(favorite);
    }
  }


  @Override
  protected void afterProcess(List<Note> notes) {
    EventBus.getDefault().post(new NotesUpdatedEvent(notes, false, true));
  }
}