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

package it.feio.android.omninotes.helpers;

import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_UPDATE_DASHCLOCK;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.widget.ListWidgetProvider;
import it.feio.android.omninotes.widget.SingleNoteWidgetProvider;
import java.util.Arrays;
import lombok.experimental.UtilityClass;

@UtilityClass
public class WidgetsHelper {

  public static void notifyAppWidgets(Context context) {
    AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);

    int[] listWidgetIds = appWidgetManager
        .getAppWidgetIds(new ComponentName(context, ListWidgetProvider.class));
    LogDelegate.d("Notifies AppWidget data changed for widgets " + Arrays.toString(listWidgetIds));
    appWidgetManager.notifyAppWidgetViewDataChanged(listWidgetIds, R.id.widget_list);

    int[] singleNoteWidgetIds = appWidgetManager
        .getAppWidgetIds(new ComponentName(context, SingleNoteWidgetProvider.class));
    LogDelegate.d("Notifies single note widgets " + Arrays.toString(singleNoteWidgetIds));
    appWidgetManager.notifyAppWidgetViewDataChanged(singleNoteWidgetIds, R.id.single_note_list);
    refreshSingleNoteHeaders(context, appWidgetManager, singleNoteWidgetIds);

    LocalBroadcastManager.getInstance(context).sendBroadcast(new Intent(INTENT_UPDATE_DASHCLOCK));
  }

  private static void refreshSingleNoteHeaders(Context context,
      AppWidgetManager appWidgetManager, int[] appWidgetIds) {
    if (appWidgetIds.length == 0) {
      return;
    }
    Context applicationContext = context.getApplicationContext();
    new AsyncTask<Void, Void, Void>() {
      @Override
      protected Void doInBackground(Void... voids) {
        SingleNoteWidgetProvider
            .updateWidgetHeaders(applicationContext, appWidgetManager, appWidgetIds);
        return null;
      }
      // Serial execution prevents an older header state from being applied after the latest one.
    }.executeOnExecutor(AsyncTask.SERIAL_EXECUTOR);
  }

}