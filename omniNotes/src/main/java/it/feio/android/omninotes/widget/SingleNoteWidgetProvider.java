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

import static android.app.PendingIntent.FLAG_UPDATE_CURRENT;
import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static it.feio.android.omninotes.helpers.IntentHelper.immutablePendingIntentFlag;
import static it.feio.android.omninotes.helpers.IntentHelper.mutablePendingIntentFlag;
import static it.feio.android.omninotes.utils.ConstantsBase.ACTION_WIDGET;
import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static it.feio.android.omninotes.utils.ConstantsBase.PREF_WIDGET_NOTE_PREFIX;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import com.pixplicity.easyprefs.library.Prefs;
import it.feio.android.omninotes.MainActivity;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.Navigation;
import it.feio.android.omninotes.utils.TextHelper;

public class SingleNoteWidgetProvider extends AppWidgetProvider {

  @Override
  public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
    for (int appWidgetId : appWidgetIds) {
      updateAppWidget(context, appWidgetManager, appWidgetId);
    }
    super.onUpdate(context, appWidgetManager, appWidgetIds);
  }

  @Override
  public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
      int appWidgetId, Bundle newOptions) {
    updateAppWidget(context, appWidgetManager, appWidgetId);
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
  }

  @Override
  public void onDeleted(Context context, int[] appWidgetIds) {
    for (int appWidgetId : appWidgetIds) {
      Prefs.edit().remove(PREF_WIDGET_NOTE_PREFIX + appWidgetId).apply();
    }
    super.onDeleted(context, appWidgetIds);
  }

  static void updateAppWidget(Context context, AppWidgetManager appWidgetManager,
      int appWidgetId) {
    RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_single_note);
    Long noteId = getConfiguredNoteId(context, appWidgetId);
    Note note = noteId != null ? DbHelper.getInstance().getNote(noteId) : null;

    renderNoteState(context, views, noteId, note, appWidgetId);
    if (noteId == null) {
      setConfigurationAction(context, views, appWidgetId);
    } else {
      setRemoteAdapter(context, views, appWidgetId);
      setClickTemplate(context, views, appWidgetId);
    }

    appWidgetManager.updateAppWidget(appWidgetId, views);
  }

  public static void updateWidgetHeaders(Context context, AppWidgetManager appWidgetManager,
      int[] appWidgetIds) {
    for (int appWidgetId : appWidgetIds) {
      RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_single_note);
      Long noteId = getConfiguredNoteId(context, appWidgetId);
      Note note = noteId != null ? DbHelper.getInstance().getNote(noteId) : null;
      renderNoteState(context, views, noteId, note, appWidgetId);
      if (noteId == null) {
        setConfigurationAction(context, views, appWidgetId);
      }
      appWidgetManager.partiallyUpdateAppWidget(appWidgetId, views);
    }
  }

  static Long getConfiguredNoteId(Context context, int appWidgetId) {
    String value = Prefs.getString(PREF_WIDGET_NOTE_PREFIX + appWidgetId, null);
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    try {
      return Long.valueOf(value);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  static void renderNoteState(Context context, RemoteViews views, Long noteId, Note note,
      int appWidgetId) {
    if (noteId == null) {
      showStatus(context, views, R.string.widget_single_note_configure);
    } else if (note == null || Boolean.TRUE.equals(note.isTrashed())) {
      showStatus(context, views, R.string.widget_single_note_unavailable);
    } else if (Boolean.TRUE.equals(note.isLocked())) {
      showStatus(context, views, R.string.widget_single_note_locked);
    } else {
      views.setTextViewText(R.id.single_note_title, safeText(note.getTitle()));
      views.setTextViewText(R.id.single_note_date,
          TextHelper.getDateText(context, note, Navigation.getNavigation()));
      views.setViewVisibility(R.id.single_note_list, View.VISIBLE);
      views.setViewVisibility(R.id.single_note_status, View.GONE);
      setTitleAction(context, views, appWidgetId, noteId);
    }
  }

  private static void setTitleAction(Context context, RemoteViews views, int appWidgetId,
      long noteId) {
    Intent intent = new Intent(context, MainActivity.class);
    intent.setAction(ACTION_WIDGET);
    intent.putExtra(INTENT_KEY, noteId);
    intent.addFlags(FLAG_ACTIVITY_NEW_TASK);
    intent.setData(Uri.parse("single_note_widget://title/" + appWidgetId));
    PendingIntent pendingIntent = PendingIntent.getActivity(context, appWidgetId, intent,
        immutablePendingIntentFlag(FLAG_UPDATE_CURRENT));
    views.setOnClickPendingIntent(R.id.single_note_title, pendingIntent);
  }

  private static void showStatus(Context context, RemoteViews views, int messageRes) {
    views.setOnClickPendingIntent(R.id.single_note_title, null);
    views.setTextViewText(R.id.single_note_title, "");
    views.setTextViewText(R.id.single_note_date, "");
    views.setTextViewText(R.id.single_note_status, context.getString(messageRes));
    views.setViewVisibility(R.id.single_note_list, View.GONE);
    views.setViewVisibility(R.id.single_note_status, View.VISIBLE);
  }

  private static String safeText(String value) {
    return value != null ? value : "";
  }

  private static void setConfigurationAction(Context context, RemoteViews views,
      int appWidgetId) {
    Intent intent = new Intent(context, SingleNoteWidgetConfigurationActivity.class);
    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
    intent.setData(Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME)));
    PendingIntent pendingIntent = PendingIntent.getActivity(context, appWidgetId, intent,
        immutablePendingIntentFlag(FLAG_UPDATE_CURRENT));
    views.setOnClickPendingIntent(R.id.single_note_root, pendingIntent);
    views.setOnClickPendingIntent(R.id.single_note_status, pendingIntent);
  }

  private static void setRemoteAdapter(Context context, RemoteViews views, int appWidgetId) {
    Intent intent = new Intent(context, SingleNoteRemoteViewsService.class);
    intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
    intent.setData(Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME)));
    views.setRemoteAdapter(R.id.single_note_list, intent);
  }

  private static void setClickTemplate(Context context, RemoteViews views, int appWidgetId) {
    Intent intent = new Intent(context, SingleNoteWidgetActionReceiver.class);
    intent.setData(Uri.parse("single_note_widget://" + appWidgetId));
    PendingIntent pendingIntent = PendingIntent.getBroadcast(context, appWidgetId, intent,
        mutablePendingIntentFlag(FLAG_UPDATE_CURRENT));
    views.setPendingIntentTemplate(R.id.single_note_list, pendingIntent);
  }

}