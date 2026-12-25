import React from 'react';
import { useStore } from 'react-redux';
import { Route, Routes } from 'react-router';

import type { InjectableStore } from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';

import { CalendarPage } from './components/CalendarPage';
import calendarReducer from './store/calendar-slice';

import './calendar.scss';

// Register the microfrontend translations before the calendar screens are rendered by the host application.
await registerTranslations();

export { CalendarPage };

const CalendarModule = () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  const store = useStore() as InjectableStore;
  store.injectReducer('calendar', calendarReducer);
  return (
    <div className="calendar-page" data-testid="calendar-page">
      <Routes>
        <Route index element={<CalendarPage />} />
        <Route path="*" element={<CalendarPage />} />
      </Routes>
    </div>
  );
};

export default CalendarModule;
