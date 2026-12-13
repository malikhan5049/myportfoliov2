import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, isNumber, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './budget-envelope.reducer';

export const BudgetEnvelopeUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const budgetEnvelopeEntity = useAppSelector(state => state.mfg.budgetEnvelope.entity);
  const loading = useAppSelector(state => state.mfg.budgetEnvelope.loading);
  const updating = useAppSelector(state => state.mfg.budgetEnvelope.updating);
  const updateSuccess = useAppSelector(state => state.mfg.budgetEnvelope.updateSuccess);
  const offerCategoryValues = Object.keys(OfferCategory);

  const handleClose = () => {
    navigate(`/mfg/budget-envelope${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }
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
    values.periodStart = convertDateTimeToServer(values.periodStart);
    values.periodEnd = convertDateTimeToServer(values.periodEnd);
    if (values.amount !== undefined && typeof values.amount !== 'number') {
      values.amount = Number(values.amount);
    }

    const entity = {
      ...budgetEnvelopeEntity,
      ...values,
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
          periodStart: displayDefaultDateTime(),
          periodEnd: displayDefaultDateTime(),
        }
      : {
          category: 'DINING',
          ...budgetEnvelopeEntity,
          periodStart: convertDateTimeFromServer(budgetEnvelopeEntity.periodStart),
          periodEnd: convertDateTimeFromServer(budgetEnvelopeEntity.periodEnd),
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgBudgetEnvelope.home.createOrEditLabel" data-cy="BudgetEnvelopeCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgBudgetEnvelope.home.createOrEditLabel">Create or edit a BudgetEnvelope</Translate>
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
                  id="budget-envelope-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgBudgetEnvelope.userKey')}
                id="budget-envelope-userKey"
                name="userKey"
                data-cy="userKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBudgetEnvelope.category')}
                id="budget-envelope-category"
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
                label={translate('mfgApp.mfgBudgetEnvelope.periodStart')}
                id="budget-envelope-periodStart"
                name="periodStart"
                data-cy="periodStart"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBudgetEnvelope.periodEnd')}
                id="budget-envelope-periodEnd"
                name="periodEnd"
                data-cy="periodEnd"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBudgetEnvelope.amount')}
                id="budget-envelope-amount"
                name="amount"
                data-cy="amount"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/budget-envelope" replace variant="info">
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

export default BudgetEnvelopeUpdate;
