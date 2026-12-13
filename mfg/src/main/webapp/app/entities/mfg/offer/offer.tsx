import React, { useEffect, useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import { JhiItemCount, JhiPagination, TextFormat, Translate, getPaginationState } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { faSort, faSortDown, faSortUp } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import { overridePaginationStateWithQueryParams } from 'app/shared/util/entity-utils';
import { ASC, DESC, ITEMS_PER_PAGE, SORT } from 'app/shared/util/pagination.constants';

import { getEntities } from './offer.reducer';

export const Offer = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const offerList = useAppSelector(state => state.mfg.offer.entities);
  const loading = useAppSelector(state => state.mfg.offer.loading);
  const totalItems = useAppSelector(state => state.mfg.offer.totalItems);

  const getAllEntities = () => {
    dispatch(
      getEntities({
        page: paginationState.activePage - 1,
        size: paginationState.itemsPerPage,
        sort: `${paginationState.sort},${paginationState.order}`,
      }),
    );
  };

  const sortEntities = () => {
    getAllEntities();
    const endURL = `?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`;
    if (pageLocation.search !== endURL) {
      navigate(`${pageLocation.pathname}${endURL}`);
    }
  };

  useEffect(() => {
    sortEntities();
  }, [paginationState.activePage, paginationState.order, paginationState.sort]);

  useEffect(() => {
    const params = new URLSearchParams(pageLocation.search);
    const page = params.get('page');
    const sort = params.get(SORT);
    if (page && sort) {
      const sortSplit = sort.split(',');
      setPaginationState({
        ...paginationState,
        activePage: +page,
        sort: sortSplit[0],
        order: sortSplit[1],
      });
    }
  }, [pageLocation.search]);

  const sort = p => () => {
    setPaginationState({
      ...paginationState,
      order: paginationState.order === ASC ? DESC : ASC,
      sort: p,
    });
  };

  const handlePagination = currentPage =>
    setPaginationState({
      ...paginationState,
      activePage: currentPage,
    });

  const handleSyncList = () => {
    sortEntities();
  };

  const getSortIconByFieldName = (fieldName: string) => {
    const sortFieldName = paginationState.sort;
    const { order } = paginationState;
    if (sortFieldName !== fieldName) {
      return faSort;
    }
    return order === ASC ? faSortUp : faSortDown;
  };

  return (
    <div>
      <h2 id="offer-heading" data-cy="OfferHeading">
        <Translate contentKey="mfgApp.mfgOffer.home.title">Offers</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgOffer.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/mfg/offer/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgOffer.home.createLabel">Create new Offer</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {offerList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgOffer.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('offerKey')}>
                  <Translate contentKey="mfgApp.mfgOffer.offerKey">Offer Key</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('offerKey')} />
                </th>
                <th className="hand" onClick={sort('titleEn')}>
                  <Translate contentKey="mfgApp.mfgOffer.titleEn">Title En</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('titleEn')} />
                </th>
                <th className="hand" onClick={sort('titleAr')}>
                  <Translate contentKey="mfgApp.mfgOffer.titleAr">Title Ar</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('titleAr')} />
                </th>
                <th className="hand" onClick={sort('summaryEn')}>
                  <Translate contentKey="mfgApp.mfgOffer.summaryEn">Summary En</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('summaryEn')} />
                </th>
                <th className="hand" onClick={sort('summaryAr')}>
                  <Translate contentKey="mfgApp.mfgOffer.summaryAr">Summary Ar</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('summaryAr')} />
                </th>
                <th className="hand" onClick={sort('channel')}>
                  <Translate contentKey="mfgApp.mfgOffer.channel">Channel</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('channel')} />
                </th>
                <th className="hand" onClick={sort('category')}>
                  <Translate contentKey="mfgApp.mfgOffer.category">Category</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('category')} />
                </th>
                <th className="hand" onClick={sort('condition')}>
                  <Translate contentKey="mfgApp.mfgOffer.condition">Condition</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('condition')} />
                </th>
                <th className="hand" onClick={sort('price')}>
                  <Translate contentKey="mfgApp.mfgOffer.price">Price</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('price')} />
                </th>
                <th className="hand" onClick={sort('originalPrice')}>
                  <Translate contentKey="mfgApp.mfgOffer.originalPrice">Original Price</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('originalPrice')} />
                </th>
                <th className="hand" onClick={sort('currency')}>
                  <Translate contentKey="mfgApp.mfgOffer.currency">Currency</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('currency')} />
                </th>
                <th className="hand" onClick={sort('externalId')}>
                  <Translate contentKey="mfgApp.mfgOffer.externalId">External Id</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('externalId')} />
                </th>
                <th className="hand" onClick={sort('status')}>
                  <Translate contentKey="mfgApp.mfgOffer.status">Status</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('status')} />
                </th>
                <th className="hand" onClick={sort('sourceTier')}>
                  <Translate contentKey="mfgApp.mfgOffer.sourceTier">Source Tier</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('sourceTier')} />
                </th>
                <th className="hand" onClick={sort('sourceUrl')}>
                  <Translate contentKey="mfgApp.mfgOffer.sourceUrl">Source Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('sourceUrl')} />
                </th>
                <th className="hand" onClick={sort('lastVerifiedAt')}>
                  <Translate contentKey="mfgApp.mfgOffer.lastVerifiedAt">Last Verified At</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('lastVerifiedAt')} />
                </th>
                <th className="hand" onClick={sort('confidence')}>
                  <Translate contentKey="mfgApp.mfgOffer.confidence">Confidence</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('confidence')} />
                </th>
                <th className="hand" onClick={sort('deepLink')}>
                  <Translate contentKey="mfgApp.mfgOffer.deepLink">Deep Link</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('deepLink')} />
                </th>
                <th className="hand" onClick={sort('flyerUrl')}>
                  <Translate contentKey="mfgApp.mfgOffer.flyerUrl">Flyer Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('flyerUrl')} />
                </th>
                <th className="hand" onClick={sort('flyerPages')}>
                  <Translate contentKey="mfgApp.mfgOffer.flyerPages">Flyer Pages</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('flyerPages')} />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgOffer.merchant">Merchant</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgOffer.branch">Branch</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {offerList.map(offer => (
                <tr key={`entity-${offer.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/offer/${offer.id}`} variant="link" size="sm">
                      {offer.id}
                    </Button>
                  </td>
                  <td>{offer.offerKey}</td>
                  <td>{offer.titleEn}</td>
                  <td>{offer.titleAr}</td>
                  <td>{offer.summaryEn}</td>
                  <td>{offer.summaryAr}</td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferChannel.${offer.channel}`} />
                  </td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferCategory.${offer.category}`} />
                  </td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferCondition.${offer.condition}`} />
                  </td>
                  <td>{offer.price}</td>
                  <td>{offer.originalPrice}</td>
                  <td>{offer.currency}</td>
                  <td>{offer.externalId}</td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferStatus.${offer.status}`} />
                  </td>
                  <td>
                    <Translate contentKey={`mfgApp.SourceTier.${offer.sourceTier}`} />
                  </td>
                  <td>{offer.sourceUrl}</td>
                  <td>{offer.lastVerifiedAt ? <TextFormat type="date" value={offer.lastVerifiedAt} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferConfidence.${offer.confidence}`} />
                  </td>
                  <td>{offer.deepLink}</td>
                  <td>{offer.flyerUrl}</td>
                  <td>{offer.flyerPages}</td>
                  <td>{offer.merchant ? <Link to={`/mfg/merchant/${offer.merchant.id}`}>{offer.merchant.id}</Link> : ''}</td>
                  <td>{offer.branch ? <Link to={`/mfg/branch/${offer.branch.id}`}>{offer.branch.id}</Link> : ''}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button as={Link as any} to={`/mfg/offer/${offer.id}`} variant="info" size="sm" data-cy="entityDetailsButton">
                        <FontAwesomeIcon icon="eye" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.view">View</Translate>
                        </span>
                      </Button>
                      <Button
                        as={Link as any}
                        to={`/mfg/offer/${offer.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
                        variant="primary"
                        size="sm"
                        data-cy="entityEditButton"
                      >
                        <FontAwesomeIcon icon="pencil-alt" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.edit">Edit</Translate>
                        </span>
                      </Button>
                      <Button
                        onClick={() =>
                          (globalThis.location.href = `/mfg/offer/${offer.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
                        }
                        variant="danger"
                        size="sm"
                        data-cy="entityDeleteButton"
                      >
                        <FontAwesomeIcon icon="trash" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.delete">Delete</Translate>
                        </span>
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        ) : (
          !loading && (
            <div className="alert alert-warning">
              <Translate contentKey="mfgApp.mfgOffer.home.notFound">No Offers found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={offerList && offerList.length > 0 ? '' : 'd-none'}>
          <div className="justify-content-center d-flex">
            <JhiItemCount page={paginationState.activePage} total={totalItems} itemsPerPage={paginationState.itemsPerPage} i18nEnabled />
          </div>
          <div className="justify-content-center d-flex">
            <JhiPagination
              activePage={paginationState.activePage}
              onSelect={handlePagination}
              maxButtons={5}
              itemsPerPage={paginationState.itemsPerPage}
              totalItems={totalItems}
            />
          </div>
        </div>
      ) : (
        ''
      )}
    </div>
  );
};

export default Offer;
