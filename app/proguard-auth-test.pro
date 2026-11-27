# Keep the runtime reflection probe independent of the tested app's R8 map.
-keep class org.schabi.newpipe.player.vot.VotAuthParcelInstrumentation { *; }
-keep class org.schabi.newpipe.player.vot.VotAuthParcelInstrumentation$* { *; }
