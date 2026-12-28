'use strict';
const $=id=>document.getElementById(id),R=window.Remote;
const paths={
 brand:'M8 2h8q2 0 2 2v16q0 2-2 2H8q-2 0-2-2V4q0-2 2-2M9 9a3 3 0 1 0 6 0a3 3 0 1 0-6 0M10 16h4',
 tv:'M4 4h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V6q0-2 2-2M8 21h8',
 settings:'M9.6 2h4.8l.5 2.2 2 1.2 2.3-.7 2.3 4-1.6 1.7v3.2l1.6 1.7-2.3 4-2.3-.7-2 1.2-.5 2.2H9.6l-.5-2.2-2-1.2-2.3.7-2.3-4 1.6-1.7v-3.2L2.5 8.7l2.3-4 2.3.7 2-1.2zM8.5 12a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0',
 power:'M12 2v10M6.4 5.2a9 9 0 1 0 11.2 0',chevron:'M6 9l6 6 6-6',angle:'M6 15l6-6 6 6',next:'M9 6l6 6-6 6',
 play:'M4 5l10 7-10 7zM17 5h1v14h-1zM21 5h1v14h-1z',stop:'M6 5h12q1 0 1 1v12q0 1-1 1H6q-1 0-1-1V6q0-1 1-1Z',
 rewind:'M12 5v14L2 12zM22 5v14l-10-7z',forward:'M2 5v14l10-7zM12 5v14l10-7z',
 plus:'M5 12h14M12 5v14',minus:'M5 12h14',back:'M20 12H4m7-7-7 7 7 7',
 home:'M3 10l9-7 9 7v9q0 2-2 2h-4v-7H9v7H5q-2 0-2-2z',
 volume:'M3 9h4l6-5v16l-6-5H3zM16 9q3 3 0 6M19 6q6 6 0 12',
 muted:'M3 9h4l6-5v16l-6-5H3zM17 10l5 5m0-5-5 5',
 input:'M5 6V5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-1M2 12h13m-4-4 4 4-4 4',
 apps:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
 keyboard:'M4 5h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V7q0-2 2-2M6 9h.1M10 9h.1M14 9h.1M18 9h.1M6 12h.1M10 12h.1M14 12h.1M18 12h.1M8 15h8',
 dial:'M6 4h.2M12 4h.2M18 4h.2M6 10h.2M12 10h.2M18 10h.2M6 16h.2M12 16h.2M18 16h.2M12 21h.2',
 more:'M4 12h.1M12 12h.1M20 12h.1',help:'M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0M9 9a3 3 0 1 1 4.5 2.6Q12 12.2 12 14M12 18h.1',
 close:'M6 6l12 12M18 6 6 18',trash:'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7M14 10v7',
 pad:'M9 3h6v6h6v6h-6v6H9v-6H3V9h6Z',hand:'M9 13V4a1.5 1.5 0 0 1 3 0v7-3a1.5 1.5 0 0 1 3 0v3-2a1.5 1.5 0 0 1 3 0v3-1a1.5 1.5 0 0 1 3 0v4q0 6-5 6h-3q-2 0-4-2l-5-6q-1-3 2-2l3 2Z',
 refresh:'M20 9a8.5 8.5 0 1 0 0 7M20 4v5h-5',haptic:'M7 3h10v18H7zM4 7v10M20 7v10M1 10v4M23 10v4'
};
const friendly={'com.google.android.youtube.tv':'YouTube','com.netflix.ninja':'Netflix','com.amazon.amazonvideo.livingroom':'Prime Video','in.startv.hotstar':'JioHotstar','com.hotstar.android':'JioHotstar','com.google.android.apps.tv.launcherx':'Google TV','com.gathin.tvhome':'Home','com.google.android.tvlauncher':'Home','com.sonyliv':'Sony LIV','com.google.android.tv.settings':'TV settings','com.android.tv.settings':'TV settings','org.videolan.vlc':'VLC','com.disney.disneyplus':'Disney+','com.spotify.tv.android':'Spotify','com.cinejoy.tv':'Cinejoy','com.google.android.videos':'Google TV'};
