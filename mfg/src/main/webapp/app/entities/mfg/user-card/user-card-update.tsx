import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getCardProducts } from 'app/entities/mfg/card-product/card-product.reducer';

import { createEntity, getEntity, reset, updateEntity } from './user-card.reducer';

export const UserCardUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const cardProducts = useAppSelector(state => state.mfg.cardProduct.entities);
  const userCardEntity = useAppSelector(state => state.mfg.userCard.entity);
  const loading = useAppSelector(state => state.mfg.userCard.loading);
  const updating = useAppSelector(state => state.mfg.userCard.updating);
  const updateSuccess = useAppSelector(state => state.mfg.userCard.updateSuccess);

  const handleClose = () => {
    navigate(`/mfg/user-card${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getCardProducts({}));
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
      ...userCardEntity,
      ...values,
      cardProduct: cardProducts.find(it => it.id.toString() === values.cardProduct?.toString()),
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
          ...userCardEntity,
          cardProduct: userCardEntity?.cardProduct?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgUserCard.home.createOrEditLabel" data-cy="UserCardCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgUserCard.home.createOrEditLabel">Create or edit a UserCard</Translate>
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
                  id="user-card-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgUserCard.userKey')}
                id="user-card-userKey"
                name="userKey"
                data-cy="userKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField label={translate('mfgApp.mfgUserCard.label')} id="user-card-label" name="label" data-cy="label" type="text" />
              <ValidatedField
                id="user-card-cardProduct"
                name="cardProduct"
                data-cy="cardProduct"
                label={translate('mfgApp.mfgUserCard.cardProduct')}
                type="select"
                required
              >
                <option value="" key="0" />
                {cardProducts
                  ? cardProducts.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/user-card" replace variant="info">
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

export default UserCardUpdate;
