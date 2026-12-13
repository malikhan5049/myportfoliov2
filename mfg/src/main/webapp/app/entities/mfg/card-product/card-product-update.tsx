import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { createEntity, getEntity, reset, updateEntity } from './card-product.reducer';

export const CardProductUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const cardProductEntity = useAppSelector(state => state.mfg.cardProduct.entity);
  const loading = useAppSelector(state => state.mfg.cardProduct.loading);
  const updating = useAppSelector(state => state.mfg.cardProduct.updating);
  const updateSuccess = useAppSelector(state => state.mfg.cardProduct.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/card-product${location.search}`);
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

    const entity = {
      ...cardProductEntity,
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
      ? {}
      : {
          ...cardProductEntity,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgCardProduct.home.createOrEditLabel" data-cy="CardProductCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgCardProduct.home.createOrEditLabel">Create or edit a CardProduct</Translate>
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
                  id="card-product-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.issuer')}
                id="card-product-issuer"
                name="issuer"
                data-cy="issuer"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.name')}
                id="card-product-name"
                name="name"
                data-cy="name"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.network')}
                id="card-product-network"
                name="network"
                data-cy="network"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.type')}
                id="card-product-type"
                name="type"
                data-cy="type"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.tier')}
                id="card-product-tier"
                name="tier"
                data-cy="tier"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgCardProduct.imageUrl')}
                id="card-product-imageUrl"
                name="imageUrl"
                data-cy="imageUrl"
                type="text"
              />
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/card-product" replace variant="info">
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

export default CardProductUpdate;
