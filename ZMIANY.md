## Czarne pole zamiast mapy przy zmianie zakładki

- **Przełączanie z menu po lewej nie zostawia już czarnej połowy**, także gdy mapa z radiem otworzyła się z kafelka albo sama po uruchomieniu auta. Mapa zostaje wtedy na miejscu, zmienia się tylko druga aplikacja
- **Wolniejsze radia**: Launcher czeka, aż ekran główny naprawdę się pokaże, zamiast liczyć stały czas
- Otwarta zakładka jest zaznaczona w menu także wtedy, gdy zestaw otworzył się z kafelka
- W 0.8.1: gdy Android mimo wszystko nie otworzy jednej z aplikacji, Launcher sam otwiera ją jeszcze raz

Układ i ustawienia zostają. Wersja testowa: sprawdzona na emulatorach, błąd zgłoszony z prawdziwego radia.

Plik `Car-Launcher-Android.apk` jest tylko dla osób, które mają już osobny Launcher do samochodu: przeprowadza je do nowego programu.

Dane pogodowe: MET Norway.

---

**Car: switching tabs no longer leaves a black half instead of the map** (`Launcher-Android.apk`), also when the pair was opened from a tile or by itself when the car started. The map stays in place and only the other app changes. On slower head units the launcher now waits until the home screen is really shown. The open tab is marked in the menu in every case. Test version, checked on emulators, reported from a real head unit. `Car-Launcher-Android.apk` is only for people who already have the separate Car Launcher. Weather data: MET Norway.
