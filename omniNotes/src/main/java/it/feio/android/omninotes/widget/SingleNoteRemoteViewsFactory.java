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

import static it.feio.android.omninotes.utils.ConstantsBase.INTENT_KEY;
import static it.feio.android.omninotes.utils.ConstantsBase.MIME_TYPE_IMAGE;
import static it.feio.android.omninotes.utils.ConstantsBase.MIME_TYPE_SKETCH;

import android.app.Application;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.text.TextUtils;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService.RemoteViewsFactory;
import it.feio.android.omninotes.R;
import it.feio.android.omninotes.db.DbHelper;
import it.feio.android.omninotes.helpers.LogDelegate;
import it.feio.android.omninotes.helpers.SingleNoteContentParser;
import it.feio.android.omninotes.helpers.SingleNoteContentParser.Row;
import it.feio.android.omninotes.helpers.SingleNoteContentParser.RowType;
import it.feio.android.omninotes.models.Attachment;
import it.feio.android.omninotes.models.Note;
import it.feio.android.omninotes.utils.BitmapHelper;
import java.util.ArrayList;
import java.util.List;

public class SingleNoteRemoteViewsFactory implements RemoteViewsFactory {

  private static final int VIEW_TYPE_TEXT = 0;
  private static final int VIEW_TYPE_CHECKLIST = 1;
  private static final int VIEW_TYPE_ATTACHMENT = 2;
  private static final int VIEW_TYPE_COUNT = 4;
  private static final int THUMBNAIL_SIZE = 80;

  private final Context context;
  private final int appWidgetId;
  private final List<WidgetRow> rows = new ArrayList<>();
  private Long configuredNoteId;
  private int contentToken;
  private int statusMessage;

  public SingleNoteRemoteViewsFactory(Application app, Intent intent) {
    this.context = app.getApplicationContext();
    this.appWidgetId = intent
        .getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
  }

  @Override
  public void onCreate() {
    LogDelegate.d("Created single note widget " + appWidgetId);
    loadNote();
  }

  @Override
  public void onDataSetChanged() {
    LogDelegate.d("Single note widget data changed " + appWidgetId);
    loadNote();
  }

  @Override
  public void onDestroy() {
    // This callback is ambiguous: the factory can be discarded and recreated without deleting the
    // widget. Configuration cleanup belongs to SingleNoteWidgetProvider.onDeleted.
  }

  private void loadNote() {
    rows.clear();
    statusMessage = 0;
    contentToken = 0;
    configuredNoteId = SingleNoteWidgetProvider.getConfiguredNoteId(context, appWidgetId);

    if (configuredNoteId == null) {
      statusMessage = R.string.widget_single_note_configure;
      return;
    }

    Note note = DbHelper.getInstance().getNote(configuredNoteId);
    if (note == null || Boolean.TRUE.equals(note.isTrashed())) {
      statusMessage = R.string.widget_single_note_unavailable;
      return;
    }
    if (Boolean.TRUE.equals(note.isLocked())) {
      statusMessage = R.string.widget_single_note_locked;
      return;
    }

    contentToken = SingleNoteWidgetActionReceiver.contentToken(note.getContent());
    for (Row row : SingleNoteContentParser.parse(note.getContent())) {
      if (row.getType() == RowType.CHECKLIST) {
        rows.add(WidgetRow.checklist(row.getText(), row.getLineIndex(), row.isChecked()));
      } else {
        rows.add(WidgetRow.text(row.getText()));
      }
    }
    for (Attachment attachment : note.getAttachmentsList()) {
      rows.add(WidgetRow.attachment(attachment));
    }
  }

  @Override
  public int getCount() {
    return statusMessage != 0 ? 1 : rows.size();
  }

  @Override
  public RemoteViews getViewAt(int position) {
    if (statusMessage != 0) {
      return getStatusView();
    }

    WidgetRow row = rows.get(position);
    switch (row.viewType) {
      case VIEW_TYPE_CHECKLIST:
        return getChecklistView(row);
      case VIEW_TYPE_ATTACHMENT:
        return getAttachmentView(row);
      case VIEW_TYPE_TEXT:
      default:
        return getTextView(row);
    }
  }

  private RemoteViews getTextView(WidgetRow row) {
    RemoteViews view = new RemoteViews(context.getPackageName(),
        R.layout.widget_single_note_row_text);
    view.setTextViewText(R.id.row_text, row.text);
    setFillInIntent(view, baseFillInIntent());
    return view;
  }

  private RemoteViews getChecklistView(WidgetRow row) {
    RemoteViews view = new RemoteViews(context.getPackageName(),
        R.layout.widget_single_note_row_checklist);
    view.setTextViewText(R.id.row_text, row.text);
    view.setImageViewResource(R.id.row_check, row.checked
        ? R.drawable.ic_checkbox_marked_outline_indigo_18dp
        : R.drawable.ic_checkbox_blank_outline_indigo_18dp);

    Intent fillInIntent = baseFillInIntent();
    fillInIntent.putExtra(SingleNoteWidgetActionReceiver.EXTRA_TOGGLE, true);
    fillInIntent.putExtra(SingleNoteWidgetActionReceiver.EXTRA_LINE_INDEX, row.lineIndex);
    fillInIntent.putExtra(SingleNoteWidgetActionReceiver.EXTRA_CONTENT_TOKEN, contentToken);
    fillInIntent.putExtra(SingleNoteWidgetActionReceiver.EXTRA_EXPECTED_CHECKED, row.checked);
    setFillInIntent(view, fillInIntent);
    return view;
  }

  private RemoteViews getAttachmentView(WidgetRow row) {
    RemoteViews view = new RemoteViews(context.getPackageName(),
        R.layout.widget_single_note_row_attachment);
    Attachment attachment = row.attachment;
    view.setTextViewText(R.id.row_attachment_name, getAttachmentName(attachment));

    if (MIME_TYPE_IMAGE.equals(attachment.getMime_type())
        || MIME_TYPE_SKETCH.equals(attachment.getMime_type())) {
      Bitmap bitmap = BitmapHelper
          .getBitmapFromAttachment(context, attachment, THUMBNAIL_SIZE, THUMBNAIL_SIZE);
      if (bitmap != null) {
        view.setBitmap(R.id.row_attachment_image, "setImageBitmap", bitmap);
      } else {
        view.setImageViewResource(R.id.row_attachment_image, R.drawable.ic_image_white_24dp);
      }
    } else {
      view.setImageViewResource(R.id.row_attachment_image,
          R.drawable.ic_insert_drive_file_black_24dp);
    }

    setFillInIntent(view, baseFillInIntent());
    return view;
  }

  private RemoteViews getStatusView() {
    RemoteViews view = new RemoteViews(context.getPackageName(),
        R.layout.widget_single_note_row_status);
    view.setTextViewText(R.id.row_status_text, context.getString(statusMessage));
    setFillInIntent(view, baseFillInIntent());
    return view;
  }

  private Intent baseFillInIntent() {
    Intent fillInIntent = new Intent();
    if (configuredNoteId != null) {
      fillInIntent.putExtra(INTENT_KEY, configuredNoteId.longValue());
    }
    return fillInIntent;
  }

  private void setFillInIntent(RemoteViews view, Intent fillInIntent) {
    view.setOnClickFillInIntent(R.id.row_root, fillInIntent);
  }

  private static String getAttachmentName(Attachment attachment) {
    if (!TextUtils.isEmpty(attachment.getName())) {
      return attachment.getName();
    }
    if (attachment.getUri() != null && !TextUtils.isEmpty(attachment.getUri().getLastPathSegment())) {
      return attachment.getUri().getLastPathSegment();
    }
    return "";
  }

  @Override
  public RemoteViews getLoadingView() {
    return null;
  }

  @Override
  public int getViewTypeCount() {
    return VIEW_TYPE_COUNT;
  }

  @Override
  public long getItemId(int position) {
    return position;
  }

  @Override
  public boolean hasStableIds() {
    return false;
  }

  private static final class WidgetRow {

    private final int viewType;
    private final String text;
    private final int lineIndex;
    private final boolean checked;
    private final Attachment attachment;

    private WidgetRow(int viewType, String text, int lineIndex, boolean checked,
        Attachment attachment) {
      this.viewType = viewType;
      this.text = text;
      this.lineIndex = lineIndex;
      this.checked = checked;
      this.attachment = attachment;
    }

    private static WidgetRow text(String text) {
      return new WidgetRow(VIEW_TYPE_TEXT, text, -1, false, null);
    }

    private static WidgetRow checklist(String text, int lineIndex, boolean checked) {
      return new WidgetRow(VIEW_TYPE_CHECKLIST, text, lineIndex, checked, null);
    }

    private static WidgetRow attachment(Attachment attachment) {
      return new WidgetRow(VIEW_TYPE_ATTACHMENT, null, -1, false, attachment);
    }
  }

}