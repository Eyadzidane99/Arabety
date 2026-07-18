insert into public.specializations(category_code, category_name, code, name, sort_order) values
('mechanics', 'Mechanics', 'manual-transmission', 'Manual Transmission', 10),
('mechanics', 'Mechanics', 'engine-overhaul', 'Engine Overhaul', 20),
('mechanics', 'Mechanics', 'engine-diagnostics', 'Engine Diagnostics', 30),
('suspension', 'Suspension', 'suspension-diagnostics', 'Suspension Diagnostics', 40),
('suspension', 'Suspension', 'steering-repair', 'Steering Repair', 50),
('electronics', 'Electronics', 'electrical-diagnostics', 'Electrical Diagnostics', 60),
('electronics', 'Electronics', 'ecu-programming', 'ECU Programming', 70),
('car-audio', 'Car Audio / Acoustics', 'resonance-fixing', 'Resonance Fixing', 80),
('car-audio', 'Car Audio / Acoustics', 'audio-installation', 'Audio Installation', 90)
on conflict (code) do update set name = excluded.name, category_name = excluded.category_name, sort_order = excluded.sort_order;

