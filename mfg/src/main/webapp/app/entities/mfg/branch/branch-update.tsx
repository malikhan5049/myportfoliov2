import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, isNumber, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getMerchants } from 'app/entities/mfg/merchant/merchant.reducer';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './branch.reducer';

export const BranchUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const merchants = useAppSelector(state => state.mfg.merchant.entities);
  const branchEntity = useAppSelector(state => state.mfg.branch.entity);
  const loading = useAppSelector(state => state.mfg.branch.loading);
  const updating = useAppSelector(state => state.mfg.branch.updating);
  const updateSuccess = useAppSelector(state => state.mfg.branch.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/branch${location.search}`);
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
    if (values.latitude !== undefined && typeof values.latitude !== 'number') {
      values.latitude = Number(values.latitude);
    }
    if (values.longitude !== undefined && typeof values.longitude !== 'number') {
      values.longitude = Number(values.longitude);
    }
    values.verifiedAt = convertDateTimeToServer(values.verifiedAt);

    const entity = {
      ...branchEntity,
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
          verifiedAt: displayDefaultDateTime(),
        }
      : {
          ...branchEntity,
          verifiedAt: convertDateTimeFromServer(branchEntity.verifiedAt),
          merchant: branchEntity?.merchant?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgBranch.home.createOrEditLabel" data-cy="BranchCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgBranch.home.createOrEditLabel">Create or edit a Branch</Translate>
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
                  id="branch-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgBranch.addressEn')}
                id="branch-addressEn"
                name="addressEn"
                data-cy="addressEn"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.addressAr')}
                id="branch-addressAr"
                name="addressAr"
                data-cy="addressAr"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.city')}
                id="branch-city"
                name="city"
                data-cy="city"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.latitude')}
                id="branch-latitude"
                name="latitude"
                data-cy="latitude"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.longitude')}
                id="branch-longitude"
                name="longitude"
                data-cy="longitude"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                  validate: v => isNumber(v) || translate('entity.validation.number'),
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.placeId')}
                id="branch-placeId"
                name="placeId"
                data-cy="placeId"
                type="text"
              />
              <ValidatedField label={translate('mfgApp.mfgBranch.hours')} id="branch-hours" name="hours" data-cy="hours" type="text" />
              <ValidatedField
                label={translate('mfgApp.mfgBranch.verifiedAt')}
                id="branch-verifiedAt"
                name="verifiedAt"
                data-cy="verifiedAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
              />
              <ValidatedField
                id="branch-merchant"
                name="merchant"
                data-cy="merchant"
                label={translate('mfgApp.mfgBranch.merchant')}
                type="select"
                required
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
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/branch" replace variant="info">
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

export default BranchUpdate;
