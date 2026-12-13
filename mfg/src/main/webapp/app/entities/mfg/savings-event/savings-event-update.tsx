import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, isNumber, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getCommitmentItems } from 'app/entities/mfg/commitment-item/commitment-item.reducer';
import { getEntities as getOffers } from 'app/entities/mfg/offer/offer.reducer';
import { SavingsGrade } from 'app/shared/model/enumerations/savings-grade.model';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './savings-event.reducer';

export const SavingsEventUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const commitmentItems = useAppSelector(state => state.mfg.commitmentItem.entities);
  const offers = useAppSelector(state => state.mfg.offer.entities);
  const savingsEventEntity = useAppSelector(state => state.mfg.savingsEvent.entity);
  const loading = useAppSelector(state => state.mfg.savingsEvent.loading);
  const updating = useAppSelector(state => state.mfg.savingsEvent.updating);
  const updateSuccess = useAppSelector(state => state.mfg.savingsEvent.updateSuccess);
  const savingsGradeValues = Object.keys(SavingsGrade);

  const handleClose = () => {
    navigate(`/mfg/savings-event${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getCommitmentItems({}));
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
    if (values.amount !== undefined && typeof values.amount !== 'number') {
      values.amount = Number(values.amount);
    }
    values.occurredAt = convertDateTimeToServer(values.occurredAt);

    const entity = {
      ...savingsEventEntity,
      ...values,
      commitmentItem: commitmentItems.find(it => it.id.toString() === values.commitmentItem?.toString()),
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
          occurredAt: displayDefaultDateTime(),
        }
      : {
          grade: 'VERIFIED',
          ...savingsEventEntity,
          occurredAt: convertDateTimeFromServer(savingsEventEntity.occurredAt),
          commitmentItem: savingsEventEntity?.commitmentItem?.id,
          offer: savingsEventEntity?.offer?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgSavingsEvent.home.createOrEditLabel" data-cy="SavingsEventCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgSavingsEvent.home.createOrEditLabel">Create or edit a SavingsEvent</Translate>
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
                  id="savings-event-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgSavingsEvent.userKey')}
                id="savings-event-userKey"
                name="userKey"
                data-cy="userKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgSavingsEvent.amount')}
                id="savings-event-amount"
                name="amount"
                data-cy="amount"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgSavingsEvent.grade')}
                id="savings-event-grade"
                name="grade"
                data-cy="grade"
                type="select"
              >
                {savingsGradeValues.map(savingsGrade => (
                  <option value={savingsGrade} key={savingsGrade}>
                    {translate(`mfgApp.SavingsGrade.${savingsGrade}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgSavingsEvent.evidenceRef')}
                id="savings-event-evidenceRef"
                name="evidenceRef"
                data-cy="evidenceRef"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgSavingsEvent.occurredAt')}
                id="savings-event-occurredAt"
                name="occurredAt"
                data-cy="occurredAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                id="savings-event-commitmentItem"
                name="commitmentItem"
                data-cy="commitmentItem"
                label={translate('mfgApp.mfgSavingsEvent.commitmentItem')}
                type="select"
              >
                <option value="" key="0" />
                {commitmentItems
                  ? commitmentItems.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <ValidatedField
                id="savings-event-offer"
                name="offer"
                data-cy="offer"
                label={translate('mfgApp.mfgSavingsEvent.offer')}
                type="select"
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
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/savings-event" replace variant="info">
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

export default SavingsEventUpdate;
