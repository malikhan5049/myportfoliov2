import React, { useEffect } from 'react';
import { Translate } from 'react-jhipster';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import MenuItem from 'app/shared/layout/menus/menu-item';
import { addTranslationSourcePrefix, registerTranslations } from 'app/shared/reducers/locale';

// Register the microfrontend translations before the menu is rendered by the host application.
await registerTranslations();

const EntitiesMenu = () => {
  const currentLocale = useAppSelector(state => state.locale.currentLocale);
  const dispatch = useAppDispatch();
  useEffect(() => {
    // Register the microfrontend translations into the host for the current locale.
    dispatch(addTranslationSourcePrefix('mfg/'));
  }, [currentLocale]);

  return (
    <>
      {/* prettier-ignore */}
      <MenuItem icon="asterisk" to="/mfg/card-product">
        <Translate contentKey="global.menu.entities.mfgCardProduct" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/user-card">
        <Translate contentKey="global.menu.entities.mfgUserCard" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/merchant">
        <Translate contentKey="global.menu.entities.mfgMerchant" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/branch">
        <Translate contentKey="global.menu.entities.mfgBranch" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/offer">
        <Translate contentKey="global.menu.entities.mfgOffer" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/offer-window">
        <Translate contentKey="global.menu.entities.mfgOfferWindow" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/eligibility-rule">
        <Translate contentKey="global.menu.entities.mfgEligibilityRule" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/membership-programme">
        <Translate contentKey="global.menu.entities.mfgMembershipProgramme" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/commitment">
        <Translate contentKey="global.menu.entities.mfgCommitment" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/commitment-item">
        <Translate contentKey="global.menu.entities.mfgCommitmentItem" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/savings-event">
        <Translate contentKey="global.menu.entities.mfgSavingsEvent" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/budget-envelope">
        <Translate contentKey="global.menu.entities.mfgBudgetEnvelope" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/sale-season">
        <Translate contentKey="global.menu.entities.mfgSaleSeason" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/preference-signal">
        <Translate contentKey="global.menu.entities.mfgPreferenceSignal" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/mfg/usage-event">
        <Translate contentKey="global.menu.entities.mfgUsageEvent" />
      </MenuItem>
      {/* jhipster-needle-add-entity-to-menu - JHipster will add entities to the menu here */}
    </>
  );
};

export default EntitiesMenu;
