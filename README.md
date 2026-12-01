# Hourly Chime (Wear OS)

A lightweight Wear OS hourly chime app written in Kotlin (`com.example.astro.hourlychime`). It plays a synthesized high-frequency sine-wave chime with exponential decay and vibration on the hour within a configurable active hour range.

## Features

* **Hourly Chime (`AlarmManager`):** Schedules exact/idle-aware alarms on the hour (`:00`).
* **Synthesized Sine Chime (`AudioTrack`):** Generates a high-frequency sine tone with attack/release envelopes and exponential decay (`exp(-decay * t)`), plus vibration feedback.
* **Active Hours:** Configure start and end hours (supports ranges crossing midnight).
* **Battery Awareness (`< 10%`):** Cancels scheduled chime alarms when battery drops below 10% and re-arms automatically once battery returns to 10% or above.
* **Boot & Update Recovery:** Listens for boot and package replacement events to re-evaluate and reschedule alarms.

## Project Structure

* `app/src/main/AndroidManifest.xml` — Permissions, `MainActivity`, `ChimeAlarmReceiver`, and `BootAndPowerReceiver`.
* `app/src/main/java/com/example/astro/hourlychime/ChimeScheduler.kt` — Preferences, active hours check, battery threshold logic, alarm scheduling, and sine chime synthesis.
* `app/src/main/java/com/example/astro/hourlychime/MainActivity.kt` — Watch UI for enabling/disabling the chime, setting active hours, viewing status/battery, and testing the chime.

## Setup & Usage

1. Open the project folder in **Android Studio**.
2. Connect your Wear OS watch and run the `app` configuration.
3. Use **Active**, **Hours**, and **Test Chime** in the app UI to configure and test.
