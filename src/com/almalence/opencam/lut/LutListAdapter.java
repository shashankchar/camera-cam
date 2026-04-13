package com.almalence.opencam.lut;

import java.util.HashMap;
import java.util.List;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.almalence.opencam.R;

public final class LutListAdapter extends BaseAdapter
{
	public static final class Entry
	{
		public final String id;
		public final String title;
		public final CubeLutParser.CubeLut lut;
		public final boolean selected;
		public final boolean builtin;

		public Entry(String id, String title, CubeLutParser.CubeLut lut, boolean selected, boolean builtin)
		{
			this.id = id;
			this.title = title;
			this.lut = lut;
			this.selected = selected;
			this.builtin = builtin;
		}
	}

	private final LayoutInflater inflater;
	private final List<Entry> entries;
	private final HashMap<String, Bitmap> previews = new HashMap<String, Bitmap>();

	public LutListAdapter(Activity activity, List<Entry> entries)
	{
		this.inflater = activity.getLayoutInflater();
		this.entries = entries;
	}

	@Override
	public int getCount()
	{
		return entries.size();
	}

	@Override
	public Object getItem(int position)
	{
		return entries.get(position);
	}

	@Override
	public long getItemId(int position)
	{
		return position;
	}

	@Override
	public View getView(int position, View convertView, ViewGroup parent)
	{
		View view = convertView;
		ViewHolder holder;
		if (view == null)
		{
			view = inflater.inflate(R.layout.lut_list_item, parent, false);
			holder = new ViewHolder(view);
			view.setTag(holder);
		}
		else
		{
			holder = (ViewHolder) view.getTag();
		}

		Entry entry = entries.get(position);
		holder.title.setText(entry.title);
		holder.subtitle.setText(entry.builtin ? R.string.lut_builtin_label : R.string.lut_imported_label);
		holder.check.setVisibility(entry.selected ? View.VISIBLE : View.INVISIBLE);
		holder.preview.setImageBitmap(getPreview(entry));
		holder.title.setTextColor(entry.selected ? Color.WHITE : Color.parseColor("#F2F2F2"));
		holder.subtitle.setAlpha(entry.selected ? 1.0f : 0.7f);
		return view;
	}

	private Bitmap getPreview(Entry entry)
	{
		Bitmap cached = previews.get(entry.id);
		if (cached == null || cached.isRecycled())
		{
			cached = CpuLutApplier.createPreviewBitmap(entry.lut, 220, 124);
			previews.put(entry.id, cached);
		}
		return cached;
	}

	private static final class ViewHolder
	{
		final ImageView preview;
		final ImageView check;
		final TextView title;
		final TextView subtitle;

		ViewHolder(View root)
		{
			preview = (ImageView) root.findViewById(R.id.lutPreview);
			check = (ImageView) root.findViewById(R.id.lutSelectedIcon);
			title = (TextView) root.findViewById(R.id.lutTitle);
			subtitle = (TextView) root.findViewById(R.id.lutSubtitle);
			title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
			subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
		}
	}
}
