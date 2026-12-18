/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.windows;

import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.AvailableUpdateData;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.Updates;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.utils.Callback;
import com.watabou.utils.PlatformSupport;

//Downloads an update inside the game and hands it to the system installer.
public class WndUpdateInstall extends Window {

	private static final int WIDTH = 130;
	private static final int MARGIN = 3;
	private static final int BAR_HEIGHT = 5;

	private final AvailableUpdateData update;

	private RenderedTextBlock status;
	private ColorBlock barBG;
	private ColorBlock bar;
	private RedButton btnBrowser;
	private RedButton btnClose;

	private boolean finished = false;

	public WndUpdateInstall( AvailableUpdateData update ){
		super();
		this.update = update;

		RenderedTextBlock title = PixelScene.renderTextBlock(
				update.versionName == null
						? Messages.get(this, "title")
						: Messages.get(this, "versioned_title", update.versionName), 9);
		title.hardlight(TITLE_COLOR);
		title.maxWidth(WIDTH - 2*MARGIN);
		title.setPos((WIDTH - title.width())/2f, MARGIN);
		add(title);

		status = PixelScene.renderTextBlock(Messages.get(this, "downloading", 0), 6);
		status.maxWidth(WIDTH - 2*MARGIN);
		status.setPos(MARGIN, title.bottom() + 2*MARGIN);
		add(status);

		barBG = new ColorBlock(WIDTH - 2*MARGIN, BAR_HEIGHT, 0xFF222222);
		add(barBG);
		bar = new ColorBlock(1, BAR_HEIGHT, 0xFF44AA44);
		add(bar);

		btnBrowser = new RedButton(Messages.get(this, "browser"), 7){
			@Override
			protected void onClick() {
				Updates.launchUpdateExternally(WndUpdateInstall.this.update);
				hide();
			}
		};
		btnBrowser.visible = btnBrowser.active = false;
		add(btnBrowser);

		btnClose = new RedButton(Messages.get(this, "close"), 7){
			@Override
			protected void onClick() {
				hide();
			}
		};
		btnClose.visible = btnClose.active = false;
		add(btnClose);

		setProgress(0);
		layout();

		Game.platform.installUpdate(update.packageURL, new PlatformSupport.UpdateInstallListener() {
			@Override
			public void onProgress(final float progress) {
				Game.runOnRenderThread(new Callback() {
					@Override
					public void call() {
						if (finished) return;
						status.text(Messages.get(WndUpdateInstall.class, "downloading", Math.round(progress*100)));
						setProgress(progress);
						layout();
					}
				});
			}

			@Override
			public void onInstallStarted() {
				Game.runOnRenderThread(new Callback() {
					@Override
					public void call() {
						finished = true;
						status.text(Messages.get(WndUpdateInstall.class, "installing"));
						setProgress(1);
						btnBrowser.visible = btnBrowser.active = true;
						btnClose.visible = btnClose.active = true;
						layout();
					}
				});
			}

			@Override
			public void onFailed(final String reason) {
				Game.runOnRenderThread(new Callback() {
					@Override
					public void call() {
						finished = true;
						status.text(Messages.get(WndUpdateInstall.class, "failed", reason == null ? "?" : reason));
						bar.visible = barBG.visible = false;
						btnBrowser.visible = btnBrowser.active = true;
						btnClose.visible = btnClose.active = true;
						layout();
					}
				});
			}
		});
	}

	private void setProgress( float progress ){
		progress = Math.max(0, Math.min(1, progress));
		bar.size(Math.max(1, (WIDTH - 2*MARGIN) * progress), BAR_HEIGHT);
	}

	private void layout(){
		float pos = status.bottom() + 2*MARGIN;
		if (bar.visible){
			barBG.x = bar.x = MARGIN;
			barBG.y = bar.y = pos;
			pos += BAR_HEIGHT + 2*MARGIN;
		}
		if (btnBrowser.visible){
			float bw = (WIDTH - 3*MARGIN)/2f;
			btnBrowser.setRect(MARGIN, pos, bw, 16);
			btnClose.setRect(btnBrowser.right() + MARGIN, pos, bw, 16);
			pos = btnClose.bottom() + MARGIN;
		}
		resize(WIDTH, (int)pos);
	}

	@Override
	public void onBackPressed() {
		//the download can't be cancelled, so the window stays until it finishes or fails
		if (finished) super.onBackPressed();
	}
}
