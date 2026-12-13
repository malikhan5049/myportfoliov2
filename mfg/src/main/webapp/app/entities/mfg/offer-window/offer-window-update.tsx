import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getOffers } from 'app/entities/mfg/offer/offer.reducer';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './offer-window.reducer';

export const OfferWindowUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const offers = useAppSelector(state => state.mfg.offer.entities);
  const offerWindowEntity = useAppSelector(state => state.mfg.offerWindow.entity);
  const loading = useAppSelector(state => state.mfg.offerWindow.loading);
  const updating = useAppSelector(state => state.mfg.offerWindow.updating);
  const updateSuccess = useAppSelector(state => state.mfg.offerWindow.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/offer-window${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getOffers({}));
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
    values.validFrom = convertDateTimeToServer(values.validFrom);
    values.validTo = convertDateTimeToServer(values.validTo);

    const entity = {
      ...offerWindowEntity,
      ...values,
      offer: offers.find(it => it.id.toString() === values.offer?.toString()),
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
          validFrom: displayDefaultDateTime(),
          validTo: displayDefaultDateTime(),
        }
      : {
          ...offerWindowEntity,
          validFrom: convertDateTimeFromServer(offerWindowEntity.validFrom),
          validTo: convertDateTimeFromServer(offerWindowEntity.validTo),
          offer: offerWindowEntity?.offer?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgOfferWindow.home.createOrEditLabel" data-cy="OfferWindowCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgOfferWindow.home.createOrEditLabel">Create or edit a OfferWindow</Translate>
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
                  id="offer-window-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.validFrom')}
                id="offer-window-validFrom"
                name="validFrom"
                data-cy="validFrom"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.validTo')}
                id="offer-window-validTo"
                name="validTo"
                data-cy="validTo"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.daysOfWeek')}
                id="offer-window-daysOfWeek"
                name="daysOfWeek"
                data-cy="daysOfWeek"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.startTime')}
                id="offer-window-startTime"
                name="startTime"
                data-cy="startTime"
                type="time"
                placeholder="HH:mm"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.endTime')}
                id="offer-window-endTime"
                name="endTime"
                data-cy="endTime"
                type="time"
                placeholder="HH:mm"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOfferWindow.timezone')}
                id="offer-window-timezone"
                name="timezone"
                data-cy="timezone"
                type="text"
              />
              <ValidatedField
                id="offer-window-offer"
                name="offer"
                data-cy="offer"
                label={translate('mfgApp.mfgOfferWindow.offer')}
                type="select"
                required
              >
                <option value="" key="0" />
                {offers
                  ? offers.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/offer-window" replace variant="info">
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

export default OfferWindowUpdate;
