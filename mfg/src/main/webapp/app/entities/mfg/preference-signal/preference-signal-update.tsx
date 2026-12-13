import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getMerchants } from 'app/entities/mfg/merchant/merchant.reducer';
import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './preference-signal.reducer';

export const PreferenceSignalUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const merchants = useAppSelector(state => state.mfg.merchant.entities);
  const preferenceSignalEntity = useAppSelector(state => state.mfg.preferenceSignal.entity);
  const loading = useAppSelector(state => state.mfg.preferenceSignal.loading);
  const updating = useAppSelector(state => state.mfg.preferenceSignal.updating);
  const updateSuccess = useAppSelector(state => state.mfg.preferenceSignal.updateSuccess);
  const offerCategoryValues = Object.keys(OfferCategory);

  const handleClose = () => {
    navigate(`/mfg/preference-signal${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getMerchants({}));
  }, []);

  useEffect(() => {
    if (updateSuccess) {
      handleClose();
    }
  }, [updateSuccess]);

  const saveEntity = values => {
    if (values.id !== undefined && typeof values.id !== 'number') {
      values.id = Number(values.id);
    }
    if (values.weight !== undefined && typeof values.weight !== 'number') {
      values.weight = Number(values.weight);
    }
    values.updatedAt = convertDateTimeToServer(values.updatedAt);

    const entity = {
      ...preferenceSignalEntity,
      ...values,
      merchant: merchants.find(it => it.id.toString() === values.merchant?.toString()),
    };

    if (isNew) {
      dispatch(createEntity(entity));
    } else {
      dispatch(updateEntity(entity));
    }
  };

  const defaultValues = () =>
    isNew
      ? {
          updatedAt: displayDefaultDateTime(),
        }
      : {
          category: 'DINING',
          ...preferenceSignalEntity,
          updatedAt: convertDateTimeFromServer(preferenceSignalEntity.updatedAt),
          merchant: preferenceSignalEntity?.merchant?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgPreferenceSignal.home.createOrEditLabel" data-cy="PreferenceSignalCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgPreferenceSignal.home.createOrEditLabel">Create or edit a PreferenceSignal</Translate>
          </h2>
        </Col>
      </Row>
      <Row className="justify-content-center">
        <Col md="8">
          {loading ? (
            <p>Loading...</p>
          ) : (
            <ValidatedForm mode="all" defaultValues={defaultValues()} onSubmit={saveEntity}>
              {!isNew && (
                <ValidatedField
                  name="id"
                  required
                  readOnly
                  id="preference-signal-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgPreferenceSignal.userKey')}
                id="preference-signal-userKey"
                name="userKey"
                data-cy="userKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgPreferenceSignal.category')}
                id="preference-signal-category"
                name="category"
                data-cy="category"
                type="select"
              >
                {offerCategoryValues.map(offerCategory => (
                  <option value={offerCategory} key={offerCategory}>
                    {translate(`mfgApp.OfferCategory.${offerCategory}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgPreferenceSignal.attribute')}
                id="preference-signal-attribute"
                name="attribute"
                data-cy="attribute"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgPreferenceSignal.weight')}
                id="preference-signal-weight"
                name="weight"
                data-cy="weight"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgPreferenceSignal.updatedAt')}
                id="preference-signal-updatedAt"
                name="updatedAt"
                data-cy="updatedAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                id="preference-signal-merchant"
                name="merchant"
                data-cy="merchant"
                label={translate('mfgApp.mfgPreferenceSignal.merchant')}
                type="select"
              >
                <option value="" key="0" />
                {merchants
                  ? merchants.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <Button
                as={Link as any}
                id="cancel-save"
                data-cy="entityCreateCancelButton"
                to="/mfg/preference-signal"
                replace
                variant="info"
              >
                <FontAwesomeIcon icon="arrow-left" />
                &nbsp;
                <span className="d-none d-md-inline">
                  <Translate contentKey="entity.action.back">Back</Translate>
                </span>
              </Button>
              &nbsp;
              <Button variant="primary" id="save-entity" data-cy="entityCreateSaveButton" type="submit" disabled={updating}>
                <FontAwesomeIcon icon="save" />
                &nbsp;
                <Translate contentKey="entity.action.save">Save</Translate>
              </Button>
            </ValidatedForm>
          )}
        </Col>
      </Row>
    </div>
  );
};

export default PreferenceSignalUpdate;
